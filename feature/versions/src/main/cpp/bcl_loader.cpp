#include <android/log.h>
#include <dlfcn.h>
#include <fcntl.h>
#include <jni.h>
#include <signal.h>
#include <stdint.h>
#include <string.h>
#include <sys/stat.h>
#include <ucontext.h>
#include <unistd.h>
#include <unwind.h>

#include <mutex>
#include <string>

#define LOG_TAG "BclNativeLoader"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {
std::mutex g_mutex;
std::string g_last_error;

// Pre-allocated async-signal-safe buffers for crash reporting
char g_crash_path[512] = {0};
char g_stage[256] = "init";
char g_alt_stack_mem[65536];
bool g_handler_installed = false;
struct sigaction g_prev_actions[6];
const int kCaughtSignals[6] = {SIGSEGV, SIGABRT, SIGBUS, SIGILL, SIGFPE, SIGTRAP};

const char* signalName(int sig) {
    switch (sig) {
        case SIGSEGV: return "SIGSEGV (11 - Invalid memory access)";
        case SIGABRT: return "SIGABRT (6 - Abort / fatal assertion)";
        case SIGBUS:  return "SIGBUS (7 - Bus error / alignment)";
        case SIGILL:  return "SIGILL (4 - Illegal instruction)";
        case SIGFPE:  return "SIGFPE (8 - Arithmetic exception)";
        case SIGTRAP: return "SIGTRAP (5 - Trap)";
        default:      return "UNKNOWN SIGNAL";
    }
}

size_t safeStrlen(const char* s) {
    size_t n = 0;
    while (s && s[n] != '\0') ++n;
    return n;
}

void writeStr(int fd, const char* s) {
    if (fd >= 0 && s) {
        (void)::write(fd, s, safeStrlen(s));
    }
}

void writeHex(int fd, uintptr_t value) {
    char buf[20];
    buf[0] = '0';
    buf[1] = 'x';
    static const char hex[] = "0123456789abcdef";
    for (int i = 0; i < 16; ++i) {
        buf[2 + i] = hex[(value >> ((15 - i) * 4)) & 0xF];
    }
    buf[18] = '\0';
    writeStr(fd, buf);
}

void writeDec(int fd, long val) {
    char buf[32];
    int pos = 0;
    if (val < 0) {
        buf[pos++] = '-';
        val = -val;
    }
    char rev[24];
    int r = 0;
    if (val == 0) {
        rev[r++] = '0';
    } else {
        while (val > 0 && r < 24) {
            rev[r++] = static_cast<char>('0' + (val % 10));
            val /= 10;
        }
    }
    while (r > 0) buf[pos++] = rev[--r];
    buf[pos] = '\0';
    writeStr(fd, buf);
}

uintptr_t stripPac(uintptr_t addr) {
#if defined(__aarch64__)
    return addr & 0x0000ffffffffffffULL;
#else
    return addr;
#endif
}

void writeFrame(int fd, int idx, uintptr_t rawAddr) {
    uintptr_t addr = stripPac(rawAddr);
    if (addr == 0) return;
    writeStr(fd, "  #");
    if (idx < 10) writeStr(fd, "0");
    writeDec(fd, idx);
    writeStr(fd, " pc ");
    writeHex(fd, addr);
    Dl_info dli{};
    if (dladdr(reinterpret_cast<void*>(addr), &dli) != 0) {
        writeStr(fd, "  ");
        writeStr(fd, dli.dli_fname ? dli.dli_fname : "(unknown)");
        if (dli.dli_fbase) {
            writeStr(fd, " + ");
            writeHex(fd, addr - reinterpret_cast<uintptr_t>(dli.dli_fbase));
        }
        if (dli.dli_sname) {
            writeStr(fd, " (");
            writeStr(fd, dli.dli_sname);
            writeStr(fd, ")");
        }
    }
    writeStr(fd, "\n");
}

struct UnwindState {
    uintptr_t frames[24];
    int count;
};

_Unwind_Reason_Code unwindCallback(struct _Unwind_Context* context, void* arg) {
    auto* state = reinterpret_cast<UnwindState*>(arg);
    if (state->count >= 24) return _URC_END_OF_STACK;
    uintptr_t pc = _Unwind_GetIP(context);
    if (pc != 0) {
        state->frames[state->count++] = pc;
    }
    return _URC_NO_REASON;
}

void writeBacktrace(int fd, int sig, uintptr_t fp, uintptr_t sp) {
    writeStr(fd, "Native backtrace:\n");
    UnwindState uw{};
    // Avoid DWARF unwind inside stack-overflow SIGSEGV/SIGBUS where stack may be corrupt
    if (sig == SIGABRT || sig == SIGTRAP || sig == SIGILL || sig == SIGFPE) {
        _Unwind_Backtrace(unwindCallback, &uw);
    }
    if (uw.count > 0) {
        for (int i = 0; i < uw.count; ++i) {
            writeFrame(fd, i, uw.frames[i]);
        }
    }
#if defined(__aarch64__)
    // Fallback / supplemental ARM64 frame-pointer walk (captures callers across stripped libc++_shared)
    if (uw.count <= 3 && fp != 0 && sp != 0 && fp >= sp && (fp - sp) < 0x200000 && (fp & 7) == 0) {
        writeStr(fd, "ARM64 FP chain:\n");
        uintptr_t curFp = fp;
        for (int i = 0; i < 20; ++i) {
            auto* pair = reinterpret_cast<const uintptr_t*>(curFp);
            uintptr_t nextFp = pair[0];
            uintptr_t savedLr = stripPac(pair[1]);
            if (savedLr == 0) break;
            writeFrame(fd, i, savedLr);
            if (nextFp <= curFp || (nextFp - curFp) > 0x100000 || (nextFp & 7) != 0) break;
            curFp = nextFp;
        }
    }
#else
    (void)fp;
    (void)sp;
#endif
}

void crashSignalHandler(int sig, siginfo_t* info, void* ctxVoid) {
    int prevIdx = -1;
    for (int i = 0; i < 6; ++i) {
        if (kCaughtSignals[i] == sig) {
            prevIdx = i;
            break;
        }
    }

    if (g_crash_path[0] != '\0') {
        int fd = ::open(g_crash_path, O_WRONLY | O_CREAT | O_TRUNC, 0600);
        if (fd >= 0) {
            writeStr(fd, "NATIVE CRASH CAUGHT BY libbcl_loader.so\n");
            writeStr(fd, "Signal: ");
            writeStr(fd, signalName(sig));
            writeStr(fd, "\n");
            if (info) {
                writeStr(fd, "si_code: ");
                writeDec(fd, info->si_code);
                writeStr(fd, "\nfault_addr: ");
                writeHex(fd, reinterpret_cast<uintptr_t>(info->si_addr));
                writeStr(fd, "\n");
            }
            writeStr(fd, "Last stage: ");
            writeStr(fd, g_stage);
            writeStr(fd, "\n");

            uintptr_t fp = 0;
            uintptr_t sp = 0;
#if defined(__aarch64__)
            if (ctxVoid) {
                auto* uc = reinterpret_cast<ucontext_t*>(ctxVoid);
                uintptr_t pc = static_cast<uintptr_t>(uc->uc_mcontext.pc);
                uintptr_t lr = static_cast<uintptr_t>(uc->uc_mcontext.regs[30]);
                fp = static_cast<uintptr_t>(uc->uc_mcontext.regs[29]);
                sp = static_cast<uintptr_t>(uc->uc_mcontext.sp);
                writeStr(fd, "ARM64 pc=");
                writeHex(fd, pc);
                writeStr(fd, " lr=");
                writeHex(fd, lr);
                writeStr(fd, " fp=");
                writeHex(fd, fp);
                writeStr(fd, " sp=");
                writeHex(fd, sp);
                writeStr(fd, "\n");

                Dl_info dli{};
                if (pc != 0 && dladdr(reinterpret_cast<void*>(pc), &dli) != 0) {
                    writeStr(fd, "PC module: ");
                    writeStr(fd, dli.dli_fname ? dli.dli_fname : "(unknown)");
                    if (dli.dli_fbase) {
                        writeStr(fd, " + ");
                        writeHex(fd, pc - reinterpret_cast<uintptr_t>(dli.dli_fbase));
                    }
                    if (dli.dli_sname) {
                        writeStr(fd, " (");
                        writeStr(fd, dli.dli_sname);
                        writeStr(fd, ")");
                    }
                    writeStr(fd, "\n");
                }
                if (lr != 0) {
                    uintptr_t strippedLr = stripPac(lr);
                    if (dladdr(reinterpret_cast<void*>(strippedLr), &dli) != 0) {
                        writeStr(fd, "LR module: ");
                        writeStr(fd, dli.dli_fname ? dli.dli_fname : "(unknown)");
                        if (dli.dli_fbase) {
                            writeStr(fd, " + ");
                            writeHex(fd, strippedLr - reinterpret_cast<uintptr_t>(dli.dli_fbase));
                        }
                        if (dli.dli_sname) {
                            writeStr(fd, " (");
                            writeStr(fd, dli.dli_sname);
                            writeStr(fd, ")");
                        }
                        writeStr(fd, "\n");
                    }
                }
            }
#elif defined(__arm__)
            if (ctxVoid) {
                auto* uc = reinterpret_cast<ucontext_t*>(ctxVoid);
                uintptr_t pc = static_cast<uintptr_t>(uc->uc_mcontext.arm_pc);
                uintptr_t lr = static_cast<uintptr_t>(uc->uc_mcontext.arm_lr);
                fp = static_cast<uintptr_t>(uc->uc_mcontext.arm_fp);
                sp = static_cast<uintptr_t>(uc->uc_mcontext.arm_sp);
                writeStr(fd, "ARM32 pc=");
                writeHex(fd, pc);
                writeStr(fd, " lr=");
                writeHex(fd, lr);
                writeStr(fd, " fp=");
                writeHex(fd, fp);
                writeStr(fd, " sp=");
                writeHex(fd, sp);
                writeStr(fd, "\n");
                Dl_info dli{};
                if (pc != 0 && dladdr(reinterpret_cast<void*>(pc), &dli) != 0) {
                    writeStr(fd, "PC module: ");
                    writeStr(fd, dli.dli_fname ? dli.dli_fname : "(unknown)");
                    if (dli.dli_fbase) {
                        writeStr(fd, " + ");
                        writeHex(fd, pc - reinterpret_cast<uintptr_t>(dli.dli_fbase));
                    }
                    if (dli.dli_sname) {
                        writeStr(fd, " (");
                        writeStr(fd, dli.dli_sname);
                        writeStr(fd, ")");
                    }
                    writeStr(fd, "\n");
                }
            }
#elif defined(__x86_64__)
            if (ctxVoid) {
                auto* uc = reinterpret_cast<ucontext_t*>(ctxVoid);
                uintptr_t pc = static_cast<uintptr_t>(uc->uc_mcontext.gregs[REG_RIP]);
                fp = static_cast<uintptr_t>(uc->uc_mcontext.gregs[REG_RBP]);
                sp = static_cast<uintptr_t>(uc->uc_mcontext.gregs[REG_RSP]);
                writeStr(fd, "x86_64 rip=");
                writeHex(fd, pc);
                writeStr(fd, " rbp=");
                writeHex(fd, fp);
                writeStr(fd, " rsp=");
                writeHex(fd, sp);
                writeStr(fd, "\n");
                Dl_info dli{};
                if (pc != 0 && dladdr(reinterpret_cast<void*>(pc), &dli) != 0) {
                    writeStr(fd, "PC module: ");
                    writeStr(fd, dli.dli_fname ? dli.dli_fname : "(unknown)");
                    if (dli.dli_fbase) {
                        writeStr(fd, " + ");
                        writeHex(fd, pc - reinterpret_cast<uintptr_t>(dli.dli_fbase));
                    }
                    if (dli.dli_sname) {
                        writeStr(fd, " (");
                        writeStr(fd, dli.dli_sname);
                        writeStr(fd, ")");
                    }
                    writeStr(fd, "\n");
                }
            }
#elif defined(__i386__)
            if (ctxVoid) {
                auto* uc = reinterpret_cast<ucontext_t*>(ctxVoid);
                uintptr_t pc = static_cast<uintptr_t>(uc->uc_mcontext.gregs[REG_EIP]);
                fp = static_cast<uintptr_t>(uc->uc_mcontext.gregs[REG_EBP]);
                sp = static_cast<uintptr_t>(uc->uc_mcontext.gregs[REG_ESP]);
                writeStr(fd, "x86 eip=");
                writeHex(fd, pc);
                writeStr(fd, " ebp=");
                writeHex(fd, fp);
                writeStr(fd, " esp=");
                writeHex(fd, sp);
                writeStr(fd, "\n");
                Dl_info dli{};
                if (pc != 0 && dladdr(reinterpret_cast<void*>(pc), &dli) != 0) {
                    writeStr(fd, "PC module: ");
                    writeStr(fd, dli.dli_fname ? dli.dli_fname : "(unknown)");
                    if (dli.dli_fbase) {
                        writeStr(fd, " + ");
                        writeHex(fd, pc - reinterpret_cast<uintptr_t>(dli.dli_fbase));
                    }
                    if (dli.dli_sname) {
                        writeStr(fd, " (");
                        writeStr(fd, dli.dli_sname);
                        writeStr(fd, ")");
                    }
                    writeStr(fd, "\n");
                }
            }
#endif
            writeBacktrace(fd, sig, fp, sp);
            (void)::fsync(fd);
            (void)::close(fd);
        }
    }

    // Restore previous handler first so any re-raise or chain cannot recurse
    if (prevIdx >= 0) {
        const struct sigaction prev = g_prev_actions[prevIdx];
        sigaction(sig, &prev, nullptr);
        if ((prev.sa_flags & SA_SIGINFO) && prev.sa_sigaction != nullptr &&
            prev.sa_sigaction != crashSignalHandler) {
            prev.sa_sigaction(sig, info, ctxVoid);
            return;
        }
        if (prev.sa_handler != SIG_DFL && prev.sa_handler != SIG_IGN && prev.sa_handler != nullptr) {
            prev.sa_handler(sig);
            return;
        }
    }
    raise(sig);
}

std::string jstringToUtf8(JNIEnv* env, jstring value) {
    if (!value) return {};
    const char* chars = env->GetStringUTFChars(value, nullptr);
    if (!chars) return {};
    std::string out(chars);
    env->ReleaseStringUTFChars(value, chars);
    return out;
}
} // namespace

extern "C" JNIEXPORT jboolean JNICALL
Java_com_bedrockcraft_launcher_feature_versions_NativeLoaderBridge_nativeInstallCrashHandler(
    JNIEnv* env,
    jclass /* clazz */,
    jstring crashFilePath
) {
    std::lock_guard<std::mutex> lock(g_mutex);
    if (!crashFilePath) return JNI_FALSE;
    const std::string path = jstringToUtf8(env, crashFilePath);
    if (path.empty() || path.size() >= sizeof(g_crash_path)) return JNI_FALSE;
    strncpy(g_crash_path, path.c_str(), sizeof(g_crash_path) - 1);
    g_crash_path[sizeof(g_crash_path) - 1] = '\0';

    if (g_handler_installed) return JNI_TRUE;

    stack_t alt{};
    alt.ss_sp = g_alt_stack_mem;
    alt.ss_size = sizeof(g_alt_stack_mem);
    alt.ss_flags = 0;
    sigaltstack(&alt, nullptr);

    for (int i = 0; i < 6; ++i) {
        struct sigaction sa{};
        sa.sa_sigaction = crashSignalHandler;
        // Do NOT put SIGABRT on altstack so Android 17 debuggerd preserves full native unwind chain
        sa.sa_flags = SA_SIGINFO | SA_NODEFER | (kCaughtSignals[i] == SIGABRT ? 0 : SA_ONSTACK);
        sigemptyset(&sa.sa_mask);
        sigaction(kCaughtSignals[i], &sa, &g_prev_actions[i]);
    }
    g_handler_installed = true;
    LOGI("Installed native crash handler -> %s", g_crash_path);
    return JNI_TRUE;
}

extern "C" JNIEXPORT void JNICALL
Java_com_bedrockcraft_launcher_feature_versions_NativeLoaderBridge_nativeSetCrashStage(
    JNIEnv* env,
    jclass /* clazz */,
    jstring stage
) {
    if (!stage) return;
    const char* chars = env->GetStringUTFChars(stage, nullptr);
    if (!chars) return;
    strncpy(g_stage, chars, sizeof(g_stage) - 1);
    g_stage[sizeof(g_stage) - 1] = '\0';
    env->ReleaseStringUTFChars(stage, chars);
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_bedrockcraft_launcher_feature_versions_NativeLoaderBridge_nativeHasSymbolInFile(
    JNIEnv* env,
    jclass /* clazz */,
    jstring libraryPath,
    jstring symbolName
) {
    std::lock_guard<std::mutex> lock(g_mutex);
    g_last_error.clear();
    if (!libraryPath || !symbolName) return JNI_FALSE;

    const std::string path = jstringToUtf8(env, libraryPath);
    const std::string sym = jstringToUtf8(env, symbolName);

    dlerror();
    void* handle = dlopen(path.c_str(), RTLD_NOLOAD);
    if (!handle) {
        const size_t slash = path.find_last_of('/');
        if (slash != std::string::npos && slash + 1 < path.size()) {
            const std::string base = path.substr(slash + 1);
            dlerror();
            handle = dlopen(base.c_str(), RTLD_NOLOAD);
        }
    }
    if (!handle) {
        const char* err = dlerror();
        g_last_error = err ? err : "Library is not loaded in process";
        return JNI_FALSE;
    }
    return dlsym(handle, sym.c_str()) != nullptr ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_bedrockcraft_launcher_feature_versions_NativeLoaderBridge_nativeLoadGlobal(
    JNIEnv* env,
    jclass /* clazz */,
    jstring libraryPath
) {
    std::lock_guard<std::mutex> lock(g_mutex);
    g_last_error.clear();
    if (!libraryPath) {
        g_last_error = "Null library path";
        return JNI_FALSE;
    }
    const std::string path = jstringToUtf8(env, libraryPath);
    dlerror();
    void* handle = dlopen(path.c_str(), RTLD_NOW | RTLD_GLOBAL);
    if (!handle) {
        const char* err = dlerror();
        g_last_error = err ? err : "dlopen(RTLD_GLOBAL) failed";
        LOGE("dlopen(RTLD_GLOBAL) failed for %s: %s", path.c_str(), g_last_error.c_str());
        return JNI_FALSE;
    }
    LOGI("Loaded global: %s", path.c_str());
    return JNI_TRUE;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_bedrockcraft_launcher_feature_versions_NativeLoaderBridge_nativeGetLastError(
    JNIEnv* env,
    jclass /* clazz */
) {
    std::lock_guard<std::mutex> lock(g_mutex);
    return env->NewStringUTF(g_last_error.c_str());
}

# BedrockCraft Proximity Voice Bridge (Behavior Pack)

Этот аддон (Script API) передаёт реальные координаты игроков (`x, y, z`), измерение (`overworld`, `nether`, `the_end`) и тег команды (`team:<имя>`) с **Minecraft Bedrock Dedicated Server (BDS)** на ваш `voice-server`.

## Почему это необходимо?
Minecraft Bedrock на Android **не предоставляет** сторонним приложениям API для чтения координат игроков или игрового чата. Поэтому настоящий **Proximity Voice Chat** возможен только при наличии моста на стороне сервера (BDS / поддерживаемого серверного ПО).

Без установленного моста голосовой чат в лаунчере честно работает в режиме **Group Voice Chat** и отображает статус *"Bridge offline / Group mode"*.

## Установка на Bedrock Dedicated Server (BDS)
1. Скопируйте папку `voice-proximity-bridge-bp/` в `behavior_packs/` вашего BDS.
2. В `scripts/main.js` укажите:
   - `VOICE_SERVER_URL` — URL вашего `voice-server` + `/api/bridge/positions`
   - `BRIDGE_SECRET` — должен совпадать с `BRIDGE_SECRET` в `voice-server/.env`
   - `SERVER_NAME` — отображаемое имя сервера
3. В файле `config/default/permissions.json` добавьте `"@minecraft/server-net"` в `allowed_modules`:
```json
{
  "allowed_modules": [
    "@minecraft/server",
    "@minecraft/server-ui",
    "@minecraft/server-net"
  ]
}
```
4. Включите Beta APIs в настройках мира (`experiments`) и активируйте behavior pack в `worlds/<world_name>/world_behavior_packs.json`:
```json
[
  {
    "pack_id": "7b9a43f2-2d4c-4c0a-9b88-1d0f4e6a3201",
    "version": [1, 0, 0]
  }
]
```
5. (Опционально) Для командных каналов назначьте игрокам теги:
   ```
   /tag "PlayerName" add team:red
   /tag "OtherPlayer" add team:blue
   ```
6. В лаунчере Android подключитесь к комнате с включённым режимом **Proximity** и убедитесь, что ваш `Gamertag` в профиле совпадает с ником игрока на BDS.

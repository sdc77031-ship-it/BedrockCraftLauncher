package com.bedrockcraft.launcher.feature.launcher

import com.bedrockcraft.launcher.core.database.NewsCacheEntity
import com.bedrockcraft.launcher.core.database.NewsDao
import com.bedrockcraft.launcher.core.model.NewsArticle
import com.bedrockcraft.launcher.core.network.MojangNewsApi
import com.bedrockcraft.launcher.core.network.NetworkFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class NewsRepository(
    private val newsDao: NewsDao,
    private val api: MojangNewsApi = NetworkFactory.mojangNewsApi
) {
    val cachedNews: Flow<List<NewsArticle>> = newsDao.observeAll().map { list ->
        list.map {
            NewsArticle(
                id = it.id,
                title = it.title,
                summary = it.summary,
                date = it.date,
                category = it.category,
                imageUrl = it.imageUrl,
                readMoreUrl = it.readMoreUrl
            )
        }
    }

    suspend fun refresh(): Result<Int> = runCatching {
        val response = api.fetchNews()
        val bedrockEntries = response.entries.filter { entry ->
            entry.newsType.any { it.contains("bedrock", ignoreCase = true) } ||
                entry.category.contains("bedrock", ignoreCase = true) ||
                entry.category.contains("windows", ignoreCase = true) ||
                entry.category.contains("minecraft", ignoreCase = true)
        }.take(20)

        val now = System.currentTimeMillis()
        val entities = bedrockEntries.mapNotNull { e ->
            if (e.id.isBlank() || e.title.isBlank()) return@mapNotNull null
            val relImg = e.playPageImage?.url ?: e.newsPageImage?.url
            val fullImg = relImg?.let {
                if (it.startsWith("http")) it else NetworkFactory.MOJANG_CONTENT_BASE.trimEnd('/') + "/" + it.trimStart('/')
            }
            NewsCacheEntity(
                id = e.id,
                title = e.title,
                summary = e.text,
                date = e.date,
                category = e.category.ifBlank { "Minecraft" },
                imageUrl = fullImg,
                readMoreUrl = e.readMoreLink,
                cachedAt = now
            )
        }
        if (entities.isNotEmpty()) {
            newsDao.upsertAll(entities)
        }
        entities.size
    }
}

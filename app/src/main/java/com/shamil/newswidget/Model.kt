package com.shamil.newswidget

/** Канал из списка пользователя. */
data class Channel(val username: String, val title: String, val enabled: Boolean = true)

/** Один пост, уже разобранный из t.me/s/<канал>. */
data class Post(
    val channel: String,       // username канала (без @)
    val channelTitle: String,  // отображаемое имя канала
    val id: Long,              // номер поста в канале
    val title: String,         // первая строка/предложение (обрезанное)
    val body: String,          // остальной текст
    val timeMillis: Long,      // время публикации, UTC epoch ms
) {
    val link: String get() = "https://t.me/$channel/$id"
    val key: String get() = "$channel/$id"
}

/** Результат разбора страницы канала. */
data class ChannelPage(val username: String, val title: String, val posts: List<Post>)

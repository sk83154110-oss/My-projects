package com.accessible.chess

enum class MaiaModel(
    val id: String,
    val label: String,
    val parameters: String,
    val megabytes: Int,
    val byteSize: Long,
    val moveTime: String,
    val url: String
) {
    M5(
        id = "maia3-5m",
        label = "5M",
        parameters = "5 million",
        megabytes = 21,
        byteSize = 20_968_519L,
        moveTime = "about a quarter of a second per move",
        url = "https://huggingface.co/bqrio/maia3-onnx/resolve/main/maia3-5m.fp32.onnx"
    ),
    M23(
        id = "maia3-23m",
        label = "23M",
        parameters = "23 million",
        megabytes = 91,
        byteSize = 91_018_126L,
        moveTime = "about half a second per move",
        url = "https://huggingface.co/bqrio/maia3-onnx/resolve/main/maia3-23m.fp32.onnx"
    ),
    M79(
        id = "maia3-79m",
        label = "79M",
        parameters = "79 million",
        megabytes = 312,
        byteSize = 311_720_935L,
        moveTime = "about one and a half seconds per move",
        url = "https://huggingface.co/bqrio/maia3-onnx/resolve/main/maia3-79m.fp32.onnx"
    );

    val fileName: String get() = "$id.fp32.onnx"

    /** The one English line a model row reads, the same in every language. */
    val rowLine: String
        get() = "Maia 3, $parameters parameters, $megabytes MB, $moveTime"

    companion object {
        fun fromId(id: String?): MaiaModel? = entries.firstOrNull { it.id == id }
    }
}

object MaiaRatings {
    const val DEFAULT_RATING: Int = 1500

    /** Maia's own rating range: 600 to 2600 in steps of 100, 21 stops. */
    val STOPS: List<Int> = (0..20).map { 600 + it * 100 }

    val MAX_INDEX: Int get() = STOPS.lastIndex
    val SLIDER_STEPS: Int get() = (STOPS.size - 2).coerceAtLeast(0)

    fun normalize(rating: Int?): Int =
        if (rating != null && rating in STOPS) rating else DEFAULT_RATING

    fun indexFor(rating: Int?): Int =
        STOPS.indexOf(normalize(rating)).coerceAtLeast(0)

    fun ratingForIndex(index: Int): Int =
        STOPS[index.coerceIn(0, STOPS.lastIndex)]
}

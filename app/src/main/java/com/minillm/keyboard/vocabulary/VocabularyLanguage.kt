package com.minillm.keyboard.vocabulary

/** Languages supported by the vocabulary system. */
enum class VocabularyLanguage(
    @JvmField val fileName: String,
    @JvmField val assetName: String,
    @JvmField val displayName: String
) {
    THAI("words_th.txt", "words_th.txt", "Thai"),
    ENGLISH("words_en.txt", "words_en.txt", "English");

    companion object {
        fun fromFileName(name: String): VocabularyLanguage =
            if (name.contains("en", ignoreCase = true)) ENGLISH else THAI
    }
}

package app.aegis.vault

object Suggestions {
    fun filterWords(dictionary: List<String>, prefix: CharArray, limit: Int = 4): List<String> {
        if (prefix.isEmpty() || limit <= 0) return emptyList()
        if (dictionary === Mnemonic.WORDS_LIST) {
            val indices = Mnemonic.resolve(prefix)
            return indices.take(limit).map { Mnemonic.WORDS_LIST[it] }
        }
        val norm = Mnemonic.normalizeWord(prefix)
        if (norm.isEmpty()) return emptyList()
        val res = ArrayList<String>(limit)
        for (word in dictionary) {
            if (word.startsWith(norm)) {
                res.add(word)
                if (res.size >= limit) break
            }
        }
        return res
    }
}

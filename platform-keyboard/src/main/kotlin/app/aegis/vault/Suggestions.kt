package app.aegis.vault

object Suggestions {
    fun filterWords(dictionary: List<String>, prefix: CharArray, limit: Int = 4): List<String> {
        if (prefix.isEmpty()) return emptyList()
        val res = ArrayList<String>(limit)
        for (word in dictionary) {
            if (word.length >= prefix.size) {
                var match = true
                for (i in prefix.indices) {
                    if (word[i] != prefix[i]) {
                        match = false
                        break
                    }
                }
                if (match) {
                    res.add(word)
                    if (res.size >= limit) break
                }
            }
        }
        return res
    }
}

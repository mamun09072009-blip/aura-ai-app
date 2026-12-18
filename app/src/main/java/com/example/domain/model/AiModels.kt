package com.example.domain.model

enum class ThemeMode(val key: String) {
    SYSTEM("system"),
    DARK("dark"),
    LIGHT("light");

    companion object {
        fun fromKey(key: String?): ThemeMode =
            entries.firstOrNull { it.key == key } ?: DARK
    }
}

enum class PreferredLanguage(val key: String) {
    BILINGUAL("bilingual"),
    BENGALI("bengali"),
    ENGLISH("english");

    companion object {
        fun fromKey(key: String?): PreferredLanguage =
            entries.firstOrNull { it.key == key } ?: BILINGUAL
    }
}

enum class AiPersona(
    val id: String,
    val title: String,
    val subtitle: String,
    val starterPrompts: List<String>
) {
    GENERAL(
        id = "general",
        title = "Aura Core",
        subtitle = "All-purpose personal assistant",
        starterPrompts = listOf(
            "আমার আজকের কাজের একটা সুন্দর রুটিন তৈরি করে দাও",
            "Explain quantum computing simply with an everyday analogy",
            "Help me plan a productive weekend learning schedule"
        )
    ),
    CODER(
        id = "coder",
        title = "Code Architect",
        subtitle = "Kotlin, Python, UI & debugging",
        starterPrompts = listOf(
            "Write a clean Jetpack Compose animated shimmer card",
            "Explain Coroutines StateFlow vs SharedFlow with examples",
            "Python দিয়ে একটা ডেটা অ্যানালাইসিস স্ক্রিপ্ট লিখে দাও"
        )
    ),
    WRITER(
        id = "writer",
        title = "Creative Writer",
        subtitle = "Emails, stories & polished copy",
        starterPrompts = listOf(
            "একটি প্রফেশনাল জব অ্যাপ্লিকেশন ইমেইল লিখে দাও",
            "Write a short inspiring intro for my portfolio website",
            "Polish my paragraph to sound confident and concise"
        )
    ),
    TUTOR(
        id = "tutor",
        title = "Study Tutor",
        subtitle = "Step-by-step explanations & quizzes",
        starterPrompts = listOf(
            "আমাকে সহজে ডাটা স্ট্রাকচার ও অ্যালগরিদম বোঝাও",
            "Quiz me with 3 tricky questions on World History",
            "Break down photosynthesis step by step"
        )
    ),
    TRANSLATOR(
        id = "translator",
        title = "BN ↔ EN Pro",
        subtitle = "Natural Bengali & English translation",
        starterPrompts = listOf(
            "Translate to natural Bengali: Innovation thrives where curiosity meets discipline.",
            "ইংরেজিতে সুন্দরভাবে অনুবাদ করো: আমি প্রতিদিন নতুন কিছু শিখতে ভালোবাসি।",
            "Rewrite this message in polite formal English"
        )
    ),
    ANALYST(
        id = "analyst",
        title = "Deep Analyst",
        subtitle = "Pros & cons, strategy & summaries",
        starterPrompts = listOf(
            "Compare remote work vs hybrid work with a decision matrix",
            "একটি নতুন অনলাইন বিজনেস শুরু করার SWOT অ্যানালাইসিস করো",
            "Summarize key takeaways and action items from meeting notes"
        )
    );

    companion object {
        fun fromId(id: String?): AiPersona =
            entries.firstOrNull { it.id == id } ?: GENERAL
    }
}

enum class StudioTool(
    val id: String,
    val title: String,
    val subtitle: String,
    val inputHint: String,
    val defaultPrompt: String
) {
    CODE_ARCHITECT(
        id = "code_architect",
        title = "Code Architect",
        subtitle = "Generate, refactor, or explain clean code",
        inputHint = "Describe the function, bug, or language…",
        defaultPrompt = "Create a thread-safe Kotlin debounce helper for search queries"
    ),
    SMART_WRITER(
        id = "smart_writer",
        title = "Smart Writer",
        subtitle = "Draft emails, captions, or essays instantly",
        inputHint = "What do you want to write & in what tone?",
        defaultPrompt = "একটি প্রজেক্ট আপডেট ইমেইল লিখো বন্ধুসুলভ ও প্রফেশনাল টোনে"
    ),
    BILINGUAL_TRANSLATOR(
        id = "bilingual_translator",
        title = "BN ↔ EN Translator",
        subtitle = "Context-aware natural translation",
        inputHint = "Paste Bengali or English text to translate…",
        defaultPrompt = "Technology is best when it brings people together and simplifies daily life."
    ),
    STUDY_FLASHCARDS(
        id = "study_flashcards",
        title = "Study Flashcards",
        subtitle = "Turn any topic into Q&A revision cards",
        inputHint = "Enter a topic or paste study notes…",
        defaultPrompt = "Android Jetpack Compose Lifecycle & State Management"
    ),
    DAY_PLANNER(
        id = "day_planner",
        title = "Focus Day Planner",
        subtitle = "Time-blocked schedule tailored to your goals",
        inputHint = "List your tasks & available hours…",
        defaultPrompt = "Study 2 hours, build app UI 3 hours, exercise 45 mins, read before sleep"
    )
}

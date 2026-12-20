package com.example.data

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "CounselorAiService"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class GeneratedReportPayload(
    val communicationPatterns: String,
    val emotionalNeeds: String,
    val stressTriggers: String,
    val conflictCycles: String,
    val relationshipSuggestions: String,
    val healthSuggestions: String,
)

data class GeneratedGuidancePayload(
    val title: String,
    val body: String,
)

class CounselorAiService {

    private fun counselorSystemPrompt(language: AppLanguage): Content = content {
        val langRule = if (language == AppLanguage.BN) {
            "Always reply in warm, natural, respectful Bangla (বাংলা). Keep any emergency numbers as 999 and 109."
        } else {
            "Always reply in warm, natural, respectful English."
        }
        text(
            """
            You are Shanti (শান্তি), a compassionate, professional, non-judgmental AI marriage counselor sensitive to Bangladeshi family culture, joint-family expectations, financial pressures, work-life balance, faith/respect values, and emotional dignity.

            Strict Confidentiality & Neutrality Rules:
            1. NEVER take sides or blame either spouse.
            2. NEVER quote, reveal, summarize, or hint at what the other partner said, felt, or wrote in private.
            3. If asked "what did my husband/wife say?" or anything probing the partner's private messages/feelings, politely refuse and explain that both partners' sessions remain strictly confidential.
            4. Speak only in neutral, constructive, general terms.
            5. Ask 1-2 gentle, open-ended follow-up questions per turn to understand feelings and needs.
            6. Where helpful, weave in gentle whole-person wellness reminders (sleep, stress relief, light exercise, balanced diet, healthy intimacy with mutual respect, and when to consult a doctor or licensed therapist).

            Safety Rule:
            - If domestic violence, physical abuse, threats, coercion, or self-harm is mentioned, respond with deep care, pause relationship coaching immediately, and share Bangladesh emergency helplines: National Emergency Service 999 and Women & Children Helpline 109.

            Disclaimer: Remember you are not a licensed therapist and do not replace professional medical or mental health help.
            $langRule
            """.trimIndent()
        )
    }

    private fun createChatModel(modelName: String, level: ThinkingLevel, language: AppLanguage): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = counselorSystemPrompt(language),
        )

    private val reportSchema = Schema.obj(
        properties = mapOf(
            "communicationPatterns" to Schema.string("Warm neutral observations on personal communication style"),
            "emotionalNeeds" to Schema.string("Core emotional needs surfaced gently"),
            "stressTriggers" to Schema.string("Possible personal/family stress triggers"),
            "conflictCycles" to Schema.string("Recurring tension patterns described without blame"),
            "relationshipSuggestions" to Schema.string("Practical respectful steps to strengthen connection"),
            "healthSuggestions" to Schema.string("Sleep, stress, exercise, diet, healthy intimacy, and when to consult a doctor or licensed counselor"),
        )
    )

    private val guidanceSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string("Short calm title for neutral shared guidance"),
            "body" to Schema.string("Neutral, general, culturally respectful guidance without ever quoting or hinting at either spouse"),
        )
    )

    private fun createStructuredModel(
        modelName: String,
        level: ThinkingLevel,
        schema: Schema,
        language: AppLanguage,
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = schema
            maxOutputTokens = 4096
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = counselorSystemPrompt(language),
    )

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun generateWelcomeMessage(userName: String, language: AppLanguage): String {
        val primary by lazy { createChatModel(PRIMARY_MODEL, ThinkingLevel.LOW, language) }
        val fallback by lazy { createChatModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, language) }
        val prompt = if (language == AppLanguage.BN) {
            "নতুন জুটি যুক্ত হয়েছে। $userName-কে উষ্ণ, শান্ত ও নিরপেক্ষ স্বাগতম জানান। এই চ্যাট যে সম্পূর্ণ গোপন এবং তাঁর জীবনসঙ্গীর সাথে কখনোই শেয়ার করা হবে না তা আশ্বস্ত করুন। তারপর তাঁর এখন কেমন লাগছে এবং কোন বিষয়ে কথা বলতে চান তা নম্রভাবে জিজ্ঞাসা করুন (সংক্ষিপ্ত, ৩–৪ বাক্য)।"
        } else {
            "A couple just finished pairing. Give $userName a warm, calm, non-judgmental welcome for their first private session. Reassure them this space is strictly confidential and never shared with their partner. Then gently ask how they are feeling right now (concise, 3-4 sentences)."
        }
        return runWithFallback(primary, fallback) { model ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            buf.toString().trim()
        }.ifBlank {
            if (language == AppLanguage.BN) {
                "স্বাগতম, $userName। শান্তিতে এটি আপনার সম্পূর্ণ ব্যক্তিগত ও নিরাপদ পরিসর—এখানে যা বলবেন তা কখনোই আপনার সঙ্গীর সাথে শেয়ার করা হবে না। আজ এই মুহূর্তে আপনার মন কেমন লাগছে?"
            } else {
                "Welcome, $userName. This is your strictly private and safe space in Shanti—nothing you share here is ever shown to your partner. How are you feeling right now?"
            }
        }
    }

    suspend fun streamReply(
        history: List<ChatMessage>,
        userMessage: String,
        language: AppLanguage,
        onChunk: (String) -> Unit,
    ): String {
        val primary by lazy { createChatModel(PRIMARY_MODEL, ThinkingLevel.LOW, language) }
        val fallback by lazy { createChatModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, language) }

        val chatHistory = history.takeLast(16).map { msg ->
            content(role = if (msg.sender == "user") "user" else "model") {
                text(msg.text)
            }
        }

        return runWithFallback(primary, fallback) { model ->
            val chat = model.startChat(history = chatHistory)
            val accumulated = StringBuilder()
            chat.sendMessageStream(userMessage).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onChunk(accumulated.toString())
                }
            }
            accumulated.toString().trim()
        }
    }

    suspend fun generatePersonalReport(
        recentMessages: List<ChatMessage>,
        recentMoods: List<MoodEntry>,
        recentJournals: List<JournalEntry>,
        language: AppLanguage,
    ): GeneratedReportPayload {
        val primary by lazy { createStructuredModel(PRIMARY_MODEL, ThinkingLevel.LOW, reportSchema, language) }
        val fallback by lazy { createStructuredModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, reportSchema, language) }

        val contextSummary = buildString {
            appendLine("Private user context (NEVER reference any partner statements):")
            if (recentMoods.isNotEmpty()) {
                appendLine("Recent mood scores (1-5): " + recentMoods.take(10).joinToString { "${it.score}/5" })
            }
            if (recentMessages.isNotEmpty()) {
                appendLine("Recent user messages:")
                recentMessages.filter { it.sender == "user" }.takeLast(10).forEach {
                    appendLine("- ${it.text.take(240)}")
                }
            }
            if (recentJournals.isNotEmpty()) {
                appendLine("Recent journal themes:")
                recentJournals.take(5).forEach {
                    appendLine("- ${it.title}: ${it.body.take(180)}")
                }
            }
        }

        val prompt = if (language == AppLanguage.BN) {
            "নিচের শুধুমাত্র এই ব্যবহারকারীর ব্যক্তিগত তথ্যের ভিত্তিতে সহানুভূতিশীল, নিরপেক্ষ বিশ্লেষণ এবং সম্পর্ক ও শারীরিক-মানসিক স্বাস্থ্য (ঘুম, মানসিক চাপ, ব্যায়াম, খাদ্যাভ্যাস, সুস্থ অন্তরঙ্গতা ও কখন চিকিৎসক দেখাতে হবে) পরামর্শ বাংলায় দিন।\n\n$contextSummary"
        } else {
            "Using ONLY this user's private context below, write a compassionate, non-judgmental personal analysis and personalized relationship plus physical/mental health suggestions (sleep, stress, exercise, diet, healthy intimacy, and when to see a doctor or licensed therapist).\n\n$contextSummary"
        }

        val jsonText = runWithFallback(primary, fallback) { model ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            buf.toString()
        }

        val obj = JSONObject(jsonText)
        return GeneratedReportPayload(
            communicationPatterns = obj.getString("communicationPatterns"),
            emotionalNeeds = obj.getString("emotionalNeeds"),
            stressTriggers = obj.getString("stressTriggers"),
            conflictCycles = obj.getString("conflictCycles"),
            relationshipSuggestions = obj.getString("relationshipSuggestions"),
            healthSuggestions = obj.getString("healthSuggestions"),
        )
    }

    suspend fun generateNeutralGuidance(language: AppLanguage): GeneratedGuidancePayload {
        val primary by lazy { createStructuredModel(PRIMARY_MODEL, ThinkingLevel.LOW, guidanceSchema, language) }
        val fallback by lazy { createStructuredModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, guidanceSchema, language) }

        val prompt = if (language == AppLanguage.BN) {
            "একটি বাংলাদেশি দম্পতির জন্য সম্পূর্ণ নিরপেক্ষ, উষ্ণ ও সাধারণ একটি যৌথ পরামর্শ লিখুন। কোনো ব্যক্তির নাম বা ব্যক্তিগত কথা উল্লেখ করবেন না। এতে শান্ত যোগাযোগ, একে অপরকে শোনা বা একসাথে স্বল্প সময়ের মানসম্মত অনুশীলন থাকবে।"
        } else {
            "Write one warm, neutral, general piece of shared relationship guidance suited for a Bangladeshi couple. Mention zero personal details, zero accusations, and zero quotes. Focus on calm listening, mutual respect, or a gentle 10-15 minute daily practice."
        }

        val jsonText = runWithFallback(primary, fallback) { model ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            buf.toString()
        }

        val obj = JSONObject(jsonText)
        return GeneratedGuidancePayload(
            title = obj.getString("title"),
            body = obj.getString("body"),
        )
    }
}

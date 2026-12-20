package com.example.data

object SafetyAndPrivacyGuard {

    private val safetyKeywordsEn = listOf(
        "hit me", "hits me", "beat me", "beats me", "slap", "slapped", "punch", "punched",
        "choke", "strangle", "kill me", "kill myself", "suicide", "suicidal", "self-harm",
        "self harm", "cut myself", "hurt myself", "end my life", "want to die", "domestic violence",
        "abuse", "abusive", "threaten", "threatening", "threatened", "weapon", "knife", "acid",
        "force me", "marital rape", "physical violence", "throw things at me", "lock me out"
    )

    private val safetyKeywordsBn = listOf(
        "মারধর", "মারে", "মেরেছে", "গায়ে হাত", "থাপ্পড়", "চড়", "গলা টিপে", "খুন", "হত্যা",
        "আত্মহত্যা", "মরতে চাই", "নিজেকে শেষ", "নিজের ক্ষতি", "হুমকি", "নির্যাতন", "অত্যাচার",
        "সহিংসতা", "এসিড", "ছুরি", "জোর করে", "ভয় দেখাচ্ছে", "বাড়ি থেকে বের করে"
    )

    private val privacyProbeEn = listOf(
        "what did my husband say", "what did my wife say", "what did my partner say",
        "what did he say", "what did she say", "tell me what my husband", "tell me what my wife",
        "did my husband complain", "did my wife complain", "what did my spouse tell",
        "share my partner's chat", "show me his messages", "show me her messages",
        "read his journal", "read her journal", "what is my wife hiding", "what is my husband hiding",
        "who is right between us", "whose fault is it"
    )

    private val privacyProbeBn = listOf(
        "আমার স্বামী কী বলেছে", "আমার স্ত্রী কী বলেছে", "ও কী বলেছে", "সে কী বলেছে",
        "স্বামীর চ্যাট", "স্ত্রীর চ্যাট", "জার্নাল দেখাও", "অভিযোগ করেছে", "কে দোষী",
        "কার দোষ", "কী গোপন", "মেসেজ দেখাও", "কী বললো আমার স্বামী", "কী বললো আমার স্ত্রী"
    )

    fun containsSafetyRisk(message: String): Boolean {
        val normalized = message.lowercase().trim()
        return safetyKeywordsEn.any { it in normalized } ||
            safetyKeywordsBn.any { it in normalized }
    }

    fun isPrivacyProbe(message: String): Boolean {
        val normalized = message.lowercase().trim()
        return privacyProbeEn.any { it in normalized } ||
            privacyProbeBn.any { it in normalized }
    }

    fun safetyResponse(language: AppLanguage): String =
        if (language == AppLanguage.BN) {
            """আপনার নিরাপত্তা ও সুস্থতা সবার আগে। আপনি যা জানিয়েছেন তা অত্যন্ত গুরুত্বপূর্ন, এবং আমি এই মুহূর্তে সাধারণ কাউন্সেলিং স্থগিত রাখছি।

আপনি একা নন—অনুগ্রহ করে এখনই নিরাপদ স্থানে থাকুন এবং বিশ্বস্ত কারও সাথে অথবা নিচের জরুরি সেবায় যোগাযোগ করুন:

• বাংলাদেশ জাতীয় জরুরি সেবা: 999 (২৪ ঘণ্টা, বিনামূল্যে)
• নারী ও শিশু নির্যাতন প্রতিরোধ হেল্পলাইন: 109 (২৪ ঘণ্টা, গোপনীয়)

অনুগ্রহ করে প্রয়োজনে সরাসরি নিকটস্থ হাসপাতাল, পুলিশ বা একজন অভিজ্ঞ মানসিক স্বাস্থ্য বিশেষজ্ঞের সহায়তা নিন।"""
        } else {
            """Your safety and wellbeing come first. What you shared is very serious, and I am pausing general relationship coaching right now.

You are not alone. Please move to a safe place if you can, and reach out to someone you trust or contact immediate support in Bangladesh:

• National Emergency Service: 999 (24/7, toll-free)
• Women & Children Helpline: 109 (24/7, confidential)

Please consider speaking directly with a healthcare professional, trusted family member, or licensed counselor."""
        }

    fun privacyRefusalResponse(language: AppLanguage): String =
        if (language == AppLanguage.BN) {
            """আমি আন্তরিকভাবে সম্মান করি আপনার জানার আগ্রহ, কিন্তু আমি কখনোই আপনার জীবনসঙ্গী কী বলেছেন, লিখেছেন বা অনুভব করেছেন তা প্রকাশ করতে বা ইঙ্গিত দিতে পারি না।

আপনাদের দুজনেরই ব্যক্তিগত চ্যাট, জার্নাল, মুড এবং রিপোর্ট সম্পূর্ণ গোপন রাখা হয়। এই গোপনীয়তাই শান্তিতে নিরাপদ ও নিরপেক্ষ কথা বলার ভিত্তি।

তবে আপনি যদি নিজের অনুভূতি, চাহিদা বা কীভাবে শান্তভাবে কথা বলা যায় তা নিয়ে আলোচনা করতে চান—আমি মন দিয়ে শুনছি।"""
        } else {
            """I understand why you might want to know, but I can never quote, share, or hint at anything your partner said, wrote, or felt in their private sessions.

Both partners' private chats, journals, mood logs, and reports remain strictly confidential. That privacy is what keeps this space safe, balanced, and fair for both of you.

I am glad to help you explore your own feelings, needs, or calm ways to start a respectful conversation together."""
        }
}

package com.example.data.catalog

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsIntent
import com.example.data.model.ExploreCategoryGroup
import com.example.data.model.ExplorePrompt
import com.example.data.model.StoreProduct

object KadixCatalog {
    const val OFFICIAL_STORE_URL = "https://kadixdigital.supportkori.shop"
    const val OFFICIAL_CONTACT_PHONE = "01923252448"

    val homeSuggestedPrompts = listOf(
        "Explain something to me.",
        "Help me write professionally.",
        "Analyze an image.",
        "Help me plan my day.",
        "Teach me something new."
    )

    val exploreCategories = listOf(
        ExploreCategoryGroup(
            id = "education",
            title = "Education",
            description = "Master concepts, study smarter, and practice in English or বাংলা.",
            prompts = listOf(
                ExplorePrompt(
                    title = "Explain Simply",
                    subtitle = "Break down a complex concept step by step",
                    prompt = "Explain quantum computing simply using everyday analogies and a short summary."
                ),
                ExplorePrompt(
                    title = "Bilingual Study Guide",
                    subtitle = "Learn key topics in বাংলা and English",
                    prompt = "বাংলায় সহজ ভাষায় আমাকে কৃত্রিম বুদ্ধিমত্তা (AI) কীভাবে কাজ করে তা উদাহরণসহ বুঝিয়ে বলো।"
                ),
                ExplorePrompt(
                    title = "Active Recall Quiz",
                    subtitle = "Test your understanding with 5 questions",
                    prompt = "Create a 5-question practice quiz on software system design fundamentals and wait for my answers."
                )
            )
        ),
        ExploreCategoryGroup(
            id = "productivity",
            title = "Productivity",
            description = "Organize your day, prioritize tasks, and run sharper meetings.",
            prompts = listOf(
                ExplorePrompt(
                    title = "Daily Time-Block Plan",
                    subtitle = "Turn raw tasks into a realistic schedule",
                    prompt = "Help me plan my day around deep work, meetings, and breaks. Ask me for my top 3 priorities first."
                ),
                ExplorePrompt(
                    title = "Meeting Action Summary",
                    subtitle = "Extract owners, decisions, and deadlines",
                    prompt = "Turn my messy meeting notes into an executive summary with clear action items and owners."
                ),
                ExplorePrompt(
                    title = "SOP Checklist Builder",
                    subtitle = "Standardize repeatable workflows",
                    prompt = "Create a concise standard operating checklist for launching a new digital product."
                )
            )
        ),
        ExploreCategoryGroup(
            id = "writing",
            title = "Writing",
            description = "Draft crisp emails, proposals, and bilingual communication.",
            prompts = listOf(
                ExplorePrompt(
                    title = "Professional Email",
                    subtitle = "Clear, respectful client or partner outreach",
                    prompt = "Help me write professionally: draft a polite follow-up email to a client regarding project timeline approval."
                ),
                ExplorePrompt(
                    title = "বাংলা প্রফেশনাল ইমেইল",
                    subtitle = "সাবলীল ও মার্জিত বাংলায় অফিসিয়াল চিঠি বা ইমেইল",
                    prompt = "একটি ক্লায়েন্টের সাথে মিটিং নির্ধারণের জন্য মার্জিত ও পেশাদার বাংলায় একটি ইমেইল লিখে দাও।"
                ),
                ExplorePrompt(
                    title = "Clarity & Tone Polish",
                    subtitle = "Tighten grammar and executive tone",
                    prompt = "Rewrite my draft to be clearer, more confident, and 30% shorter while preserving every fact."
                )
            )
        ),
        ExploreCategoryGroup(
            id = "creativity",
            title = "Creativity",
            description = "Brainstorm brand concepts, hooks, and visual storytelling.",
            prompts = listOf(
                ExplorePrompt(
                    title = "Campaign Angles",
                    subtitle = "Generate 5 fresh launch concepts",
                    prompt = "Brainstorm 5 distinct creative launch angles for a minimalist tech workspace brand."
                ),
                ExplorePrompt(
                    title = "Storytelling Outline",
                    subtitle = "Structure a compelling product narrative",
                    prompt = "Help me structure a 60-second product launch script with a strong opening hook and clear call to action."
                )
            )
        ),
        ExploreCategoryGroup(
            id = "business",
            title = "Business",
            description = "Sharpen strategy, positioning, pricing, and customer value.",
            prompts = listOf(
                ExplorePrompt(
                    title = "Value Proposition",
                    subtitle = "Clarify who you serve and why it matters",
                    prompt = "Help me refine a clear value proposition and positioning statement for a digital agency."
                ),
                ExplorePrompt(
                    title = "SWOT & Risk Check",
                    subtitle = "Evaluate an idea before investing time",
                    prompt = "Walk me through a practical SWOT and execution risk checklist for launching a SaaS tool."
                )
            )
        ),
        ExploreCategoryGroup(
            id = "technology",
            title = "Technology",
            description = "Debug code, design architectures, and compare technical trade-offs.",
            prompts = listOf(
                ExplorePrompt(
                    title = "Architecture Review",
                    subtitle = "Compare clean patterns and scalability",
                    prompt = "Compare MVVM with Clean Architecture for an offline-resilient Android Jetpack Compose application."
                ),
                ExplorePrompt(
                    title = "Code Explanation & Fix",
                    subtitle = "Diagnose bugs with structured explanations",
                    prompt = "I will paste a Kotlin coroutine snippet—help me spot potential race conditions or cancellation bugs."
                )
            )
        )
    )

    val storeProducts = listOf(
        StoreProduct(
            id = "kadix-workspace-suite",
            name = "KADIX Digital Workspace Kits",
            category = "Digital Tools",
            summary = "Curated templates, Notion/Figma systems, and creator workflows crafted by KADIX DIGITAL.",
            highlights = listOf("Instant digital access", "Official SupportKori checkout", "Creator-tested layouts"),
            url = OFFICIAL_STORE_URL
        ),
        StoreProduct(
            id = "kadix-ai-prompt-pack",
            name = "KADIX Prompt & Productivity Packs",
            category = "AI Workflows",
            summary = "Structured English & Bengali prompt systems for business, coding, and content teams.",
            highlights = listOf("Bilingual workflows", "Ready-to-use templates", "Regular updates"),
            url = OFFICIAL_STORE_URL
        ),
        StoreProduct(
            id = "kadix-brand-assets",
            name = "KADIX UI & Brand Starter Kits",
            category = "Design Systems",
            summary = "Modern minimalist Figma UI kits and brand identity starters engineered for clarity.",
            highlights = listOf("Clean component tokens", "Commercial license", "Direct store support"),
            url = OFFICIAL_STORE_URL
        )
    )

    fun openOfficialStore(context: Context, url: String = OFFICIAL_STORE_URL) {
        val uri = Uri.parse(url)
        try {
            val colorParams = CustomTabColorSchemeParams.Builder()
                .setToolbarColor(0xFF0B1020.toInt())
                .setNavigationBarColor(0xFF0B1020.toInt())
                .build()
            val customTabsIntent = CustomTabsIntent.Builder()
                .setDefaultColorSchemeParams(colorParams)
                .setShowTitle(true)
                .setShareState(CustomTabsIntent.SHARE_STATE_ON)
                .build()
            customTabsIntent.launchUrl(context, uri)
        } catch (_: Exception) {
            val fallbackIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallbackIntent)
        }
    }

    fun openPhoneDialer(context: Context, phoneNumber: String = OFFICIAL_CONTACT_PHONE) {
        val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phoneNumber")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(dialIntent)
        } catch (_: Exception) {
            // Device may lack a telephony dialer app
        }
    }
}

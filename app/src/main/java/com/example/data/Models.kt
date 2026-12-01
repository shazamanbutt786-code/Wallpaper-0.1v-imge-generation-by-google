package com.example.data

import androidx.annotation.DrawableRes
import androidx.annotation.Keep
import com.example.R
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.io.File

enum class AiGenerationEngine(
    val id: String,
    val modelName: String,
    val label: String,
    val shortBadge: String,
    val description: String,
    val usesCredits: Boolean
) {
    GEMINI_FLASH_LITE(
        id = "gemini_flash_lite",
        modelName = "gemini-3.1-flash-lite-image",
        label = "Nano Banana Lite",
        shortBadge = "FAST • FREE",
        description = "Ultra-fast Gemini Flash-Lite Image • No API key needed",
        usesCredits = false
    ),
    GEMINI_NANO_BANANA(
        id = "gemini_nano_banana",
        modelName = "gemini-nano-banana-2.1",
        label = "Nano Banana 2.1",
        shortBadge = "BALANCED",
        description = "Gemini Nano Banana 2.1 via Firebase AI • No API key needed",
        usesCredits = true
    ),
    GEMINI_PRO_STUDIO(
        id = "gemini_pro_studio",
        modelName = "gemini-3-pro-image",
        label = "Nano Banana Pro",
        shortBadge = "STUDIO PRO",
        description = "Gemini 3 Pro Image for ultra-detailed studio artwork",
        usesCredits = true
    )
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val aiCredits: Long = 5L,
    val proActive: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WallpaperRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val prompt: String = "",
    val category: String = "AI Studio",
    val localFileName: String = "",
    val width: Long = 1080L,
    val height: Long = 1920L,
    val upscaled: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PromptItem(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val title: String = "",
    val promptText: String = "",
    val category: String = "Abstract",
    val aspectRatio: String = "9:16",
    val status: String = "published",
    val officialAdmin: Boolean = false,
    val usageCount: Long = 0L,
    val tags: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

sealed interface WallpaperSource {
    data class Bundled(@DrawableRes val resId: Int) : WallpaperSource
    data class LocalFile(val file: File) : WallpaperSource
}

data class GalleryWallpaper(
    val id: String,
    val title: String,
    val category: String,
    val prompt: String,
    val resolutionLabel: String,
    val isUpscaled: Boolean,
    val isCurated: Boolean,
    val source: WallpaperSource
)

data class StylePreset(
    val id: String,
    val name: String,
    val category: String,
    val promptSuffix: String,
    val samplePrompt: String
)

object CuratedCatalog {
    val curatedWallpapers: List<GalleryWallpaper> = listOf(
        GalleryWallpaper(
            id = "curated_nebula_prism",
            title = "Nebula Glass Prism",
            category = "3D Sculpt",
            prompt = "Vibrant cosmic iridescent glass ribbons swirling through deep midnight obsidian space with crisp stardust particles, electric teal and molten gold highlights",
            resolutionLabel = "1080 × 1920",
            isUpscaled = false,
            isCurated = true,
            source = WallpaperSource.Bundled(R.drawable.img_wall_nebula_prism_1796090555459)
        ),
        GalleryWallpaper(
            id = "curated_aurora",
            title = "Volcanic Aurora",
            category = "Landscapes",
            prompt = "Ethereal emerald and electric cyan aurora borealis ribbons glowing above dark volcanic black sand dunes at twilight, mirror reflections",
            resolutionLabel = "1080 × 1920",
            isUpscaled = false,
            isCurated = true,
            source = WallpaperSource.Bundled(R.drawable.img_wall_aurora_1796087532460)
        ),
        GalleryWallpaper(
            id = "curated_silk",
            title = "Obsidian Gold Silk",
            category = "AMOLED",
            prompt = "Abstract 3D sculpted obsidian matte silk ribbons with luminous molten gold and sapphire rim lighting, OLED contrast",
            resolutionLabel = "1080 × 1920",
            isUpscaled = false,
            isCurated = true,
            source = WallpaperSource.Bundled(R.drawable.img_wall_sculpted_silk_1796087533447)
        ),
        GalleryWallpaper(
            id = "curated_cyber",
            title = "Midnight Glass Rain",
            category = "Cyberpunk",
            prompt = "Minimalist futuristic neon rain reflections on dark glass architecture at midnight, teal and coral bokeh lights",
            resolutionLabel = "1080 × 1920",
            isUpscaled = false,
            isCurated = true,
            source = WallpaperSource.Bundled(R.drawable.img_wall_cyber_rain_1796087533681)
        ),
        GalleryWallpaper(
            id = "curated_alpine",
            title = "Rose Gold Peaks",
            category = "Minimal",
            prompt = "Serene minimalist jagged snow-capped alpine peaks emerging from warm rose-gold and lavender dawn mist",
            resolutionLabel = "1080 × 1920",
            isUpscaled = false,
            isCurated = true,
            source = WallpaperSource.Bundled(R.drawable.img_wall_alpine_mist_1796087533907)
        )
    )

    val categories: List<String> = listOf(
        "All", "Abstract", "AMOLED", "Landscapes", "Cyberpunk", "Minimal", "3D Sculpt", "Cosmic"
    )

    val galleryCategories: List<String> = listOf(
        "All", "Saved", "AI Studio", "Upscaled", "3D Sculpt", "Landscapes", "AMOLED", "Cyberpunk", "Minimal"
    )

    val aspectRatios: List<String> = listOf("9:16", "3:4", "1:1", "16:9")

    val stylePresets: List<StylePreset> = listOf(
        StylePreset(
            id = "oled_obsidian",
            name = "OLED Obsidian",
            category = "AMOLED",
            promptSuffix = "pure black AMOLED void background, crisp rim light, high contrast",
            samplePrompt = "Sleek obsidian liquid crystal waves floating in pure black AMOLED space with subtle cyan rim light"
        ),
        StylePreset(
            id = "glass_3d",
            name = "Frosted Prism",
            category = "3D Sculpt",
            promptSuffix = "translucent frosted borosilicate glass, dispersion caustics, octane 3D render",
            samplePrompt = "Sculptural translucent frosted glass ribbons refracting electric cyan and coral caustics in a dark studio"
        ),
        StylePreset(
            id = "cyber_rain",
            name = "Neo-Tokyo Rain",
            category = "Cyberpunk",
            promptSuffix = "wet reflections on dark asphalt, teal and amber cinematic neon bokeh",
            samplePrompt = "Minimalist rain-slicked futuristic glass tower at midnight with warm amber and cyan reflections"
        ),
        StylePreset(
            id = "nordic_mist",
            name = "Nordic Calm",
            category = "Minimal",
            promptSuffix = "soft diffused Nordic dawn mist, serene geometric balance, negative space",
            samplePrompt = "Solitary black basalt ridge emerging through calm silver and rose-gold morning mist"
        ),
        StylePreset(
            id = "cosmic_nebula",
            name = "Deep Space",
            category = "Cosmic",
            promptSuffix = "deep cosmic dust clouds, crisp pinpoint stars, subtle violet cyan nebula glow",
            samplePrompt = "Luminous teal and violet spiral nebula illuminating jagged crystalline asteroids in deep space"
        )
    )

    val promptBuilderGroups: Map<String, List<String>> = linkedMapOf(
        "Lighting" to listOf("Rim lighting", "Volumetric rays", "Soft studio glow", "Bioluminescent", "Golden hour"),
        "Surface" to listOf("Frosted glass", "Liquid chrome", "Matte obsidian", "Brushed titanium", "Velvet silk"),
        "Palette" to listOf("AMOLED black", "Cyan & coral", "Iris violet", "Emerald aurora", "Warm monochrome"),
        "Composition" to listOf("Centered negative space", "Macro close-up", "Minimalist symmetry", "Sweeping diagonal")
    )

    // Expanded prebuilt Admin prompt library available offline & online
    val prebuiltAdminPrompts: List<PromptItem> = listOf(
        PromptItem(
            id = "admin_prebuilt_1",
            authorId = "admin",
            authorName = "Lumina Editorial",
            title = "Bioluminescent Tide",
            promptText = "Deep midnight ocean waves glowing with electric cyan bioluminescence under a crisp starry Milky Way sky, ultra-detailed long exposure photography, clean lockscreen composition",
            category = "Landscapes",
            aspectRatio = "9:16",
            status = "published",
            officialAdmin = true,
            usageCount = 842L,
            tags = listOf("Long Exposure", "Cyan", "Night Sky")
        ),
        PromptItem(
            id = "admin_prebuilt_2",
            authorId = "admin",
            authorName = "Lumina Editorial",
            title = "Liquid Chrome Prism",
            promptText = "Sculptural liquid chrome and frosted obsidian glass waves refracting cyan and coral rim light on a pure black AMOLED backdrop, minimalist 3D studio render",
            category = "AMOLED",
            aspectRatio = "9:16",
            status = "published",
            officialAdmin = true,
            usageCount = 764L,
            tags = listOf("OLED", "Chrome", "3D Render")
        ),
        PromptItem(
            id = "admin_prebuilt_3",
            authorId = "admin",
            authorName = "Lumina Editorial",
            title = "Kyoto Rain Reflections",
            promptText = "Quiet rain-soaked cobblestone alley in futuristic Kyoto at dusk, warm amber lanterns reflecting in dark puddles, cinematic shallow depth of field, moody editorial art",
            category = "Cyberpunk",
            aspectRatio = "9:16",
            status = "published",
            officialAdmin = true,
            usageCount = 691L,
            tags = listOf("Cinematic", "Rain", "Amber & Teal")
        ),
        PromptItem(
            id = "admin_prebuilt_4",
            authorId = "admin",
            authorName = "Lumina Editorial",
            title = "Nordic Basalt Monolith",
            promptText = "Minimalist geometric black basalt monolith standing in calm silver mist over mirror-still water, soft diffused overcast light, serene architectural wallpaper with upper negative space",
            category = "Minimal",
            aspectRatio = "9:16",
            status = "published",
            officialAdmin = true,
            usageCount = 588L,
            tags = listOf("Architecture", "Calm", "Negative Space")
        ),
        PromptItem(
            id = "admin_prebuilt_5",
            authorId = "admin",
            authorName = "Lumina Editorial",
            title = "Iridescent Quartz Bloom",
            promptText = "Macro photography of translucent crystal quartz petals glowing softly with violet and aqua internal refraction against a matte charcoal void, studio lighting",
            category = "3D Sculpt",
            aspectRatio = "9:16",
            status = "published",
            officialAdmin = true,
            usageCount = 523L,
            tags = listOf("Macro", "Crystal", "Violet")
        ),
        PromptItem(
            id = "admin_prebuilt_6",
            authorId = "admin",
            authorName = "Lumina Editorial",
            title = "Solar Eclipse Halo",
            promptText = "Total solar eclipse corona blazing with fine platinum and warm coral filaments around a pitch-black sphere, subtle atmospheric haze, pure AMOLED contrast",
            category = "Cosmic",
            aspectRatio = "9:16",
            status = "published",
            officialAdmin = true,
            usageCount = 497L,
            tags = listOf("Space", "OLED", "Minimal")
        ),
        PromptItem(
            id = "admin_prebuilt_7",
            authorId = "admin",
            authorName = "Lumina Editorial",
            title = "Obsidian Silk Dunes",
            promptText = "Sweeping abstract matte black silk dunes sculpted by wind with delicate molten gold edge highlights under soft directional studio light",
            category = "Abstract",
            aspectRatio = "9:16",
            status = "published",
            officialAdmin = true,
            usageCount = 460L,
            tags = listOf("Gold", "Silk", "Luxury")
        ),
        PromptItem(
            id = "admin_prebuilt_8",
            authorId = "admin",
            authorName = "Lumina Editorial",
            title = "Glacier Cavern Light",
            promptText = "Inside a sculpted ancient blue ice cavern with translucent sapphire walls and crisp sunlight rays filtering from above, tranquil wide-angle composition",
            category = "Landscapes",
            aspectRatio = "9:16",
            status = "published",
            officialAdmin = true,
            usageCount = 415L,
            tags = listOf("Ice", "Sapphire", "Volumetric")
        ),
        PromptItem(
            id = "admin_prebuilt_9",
            authorId = "admin",
            authorName = "Lumina Editorial",
            title = "Cybernetic Bonsai",
            promptText = "Minimalist translucent holographic bonsai tree glowing softly with cyan circuits inside a smoked glass dome on a dark slate pedestal, moody studio lighting",
            category = "Cyberpunk",
            aspectRatio = "9:16",
            status = "published",
            officialAdmin = true,
            usageCount = 392L,
            tags = listOf("Hologram", "Zen", "Neon")
        ),
        PromptItem(
            id = "admin_prebuilt_10",
            authorId = "admin",
            authorName = "Lumina Editorial",
            title = "Velvet Horizon Ring",
            promptText = "Single luminous cyan and peach gradient ring hovering above calm dark glass ripples in absolute stillness, ultra-clean minimalist lockscreen aesthetic",
            category = "Minimal",
            aspectRatio = "9:16",
            status = "published",
            officialAdmin = true,
            usageCount = 371L,
            tags = listOf("Geometric", "Clean", "Gradient")
        ),
        PromptItem(
            id = "admin_prebuilt_11",
            authorId = "admin",
            authorName = "Lumina Editorial",
            title = "Aerogel Cube Refraction",
            promptText = "Floating weightless translucent aerogel cube suspended in dark studio space catching crisp emerald and iris violet caustic rays",
            category = "3D Sculpt",
            aspectRatio = "3:4",
            status = "published",
            officialAdmin = true,
            usageCount = 340L,
            tags = listOf("Caustics", "Glass", "3D")
        ),
        PromptItem(
            id = "admin_prebuilt_12",
            authorId = "admin",
            authorName = "Lumina Editorial",
            title = "Event Horizon Gold",
            promptText = "Relativistic accretion disk of glowing amber plasma curving around a deep black gravitational singularity against subtle starfields",
            category = "Cosmic",
            aspectRatio = "16:9",
            status = "published",
            officialAdmin = true,
            usageCount = 318L,
            tags = listOf("Black Hole", "Amber", "Widescreen")
        ),
        PromptItem(
            id = "admin_prebuilt_13",
            authorId = "admin",
            authorName = "Lumina Editorial",
            title = "Ferrofluid Magnetic Spikes",
            promptText = "Macro studio shot of glossy black ferrofluid forming symmetrical magnetic peaks illuminated by cool cyan and warm copper rim lights",
            category = "Abstract",
            aspectRatio = "9:16",
            status = "published",
            officialAdmin = true,
            usageCount = 294L,
            tags = listOf("Macro", "Metallic", "Symmetry")
        ),
        PromptItem(
            id = "admin_prebuilt_14",
            authorId = "admin",
            authorName = "Lumina Editorial",
            title = "Midnight OLED Lotus",
            promptText = "Single delicate dark obsidian lotus flower with fine glowing electric teal veins centered on a true black OLED canvas",
            category = "AMOLED",
            aspectRatio = "9:16",
            status = "published",
            officialAdmin = true,
            usageCount = 276L,
            tags = listOf("AMOLED", "Botanical", "Teal")
        )
    )
}

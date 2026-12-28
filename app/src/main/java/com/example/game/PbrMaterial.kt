package com.example.game

/**
 * Physically Based Rendering (Cook-Torrance metallic-roughness + clearcoat) material preset.
 *
 * Values feed directly into LIT_FRAG's procedural noise, normal, roughness, AO,
 * Fresnel, Smith-GGX geometry, clearcoat, and sunset IBL equations.
 */
data class PbrMaterial(
    val metallic: Float,
    val clearcoat: Float = 0f,
    val clearcoatRoughness: Float = 0.16f,
    val roughnessScale: Float = 1.0f,
    val gloss: Float = 0.35f,
    val noiseMode: Float = 1f,
    val emissive: Float = 0f
)

object PbrMaterials {
    val TERRAIN_MUD = PbrMaterial(
        metallic = 0.0f,
        clearcoat = 0.18f,
        clearcoatRoughness = 0.22f,
        roughnessScale = 1.0f,
        gloss = 0.28f,
        noiseMode = 0f
    )

    val GROUND_DIRT = PbrMaterial(
        metallic = 0.0f,
        clearcoat = 0.06f,
        clearcoatRoughness = 0.35f,
        roughnessScale = 1.05f,
        gloss = 0.24f,
        noiseMode = 0f
    )

    val TRUCK_PAINT = PbrMaterial(
        metallic = 0.36f,
        clearcoat = 0.88f,
        clearcoatRoughness = 0.13f,
        roughnessScale = 0.88f,
        gloss = 0.44f,
        noiseMode = 1f
    )

    val RAW_STEEL = PbrMaterial(
        metallic = 0.86f,
        clearcoat = 0.0f,
        clearcoatRoughness = 0.30f,
        roughnessScale = 0.92f,
        gloss = 0.38f,
        noiseMode = 1f
    )

    val CHROME_METAL = PbrMaterial(
        metallic = 0.96f,
        clearcoat = 0.25f,
        clearcoatRoughness = 0.10f,
        roughnessScale = 0.42f,
        gloss = 0.78f,
        noiseMode = 1f
    )

    val ALLOY_RIM = PbrMaterial(
        metallic = 0.92f,
        clearcoat = 0.15f,
        clearcoatRoughness = 0.18f,
        roughnessScale = 0.62f,
        gloss = 0.65f,
        noiseMode = 1f
    )

    val RUSTED_STRUCTURE = PbrMaterial(
        metallic = 0.52f,
        clearcoat = 0.0f,
        clearcoatRoughness = 0.40f,
        roughnessScale = 1.04f,
        gloss = 0.32f,
        noiseMode = 1f
    )

    val PAINTED_MACHINERY = PbrMaterial(
        metallic = 0.58f,
        clearcoat = 0.45f,
        clearcoatRoughness = 0.20f,
        roughnessScale = 0.84f,
        gloss = 0.50f,
        noiseMode = 1f
    )

    val MUD_RUBBER = PbrMaterial(
        metallic = 0.0f,
        clearcoat = 0.0f,
        clearcoatRoughness = 0.50f,
        roughnessScale = 1.0f,
        gloss = 0.18f,
        noiseMode = 2f
    )

    val TIMBER_WOOD = PbrMaterial(
        metallic = 0.0f,
        clearcoat = 0.08f,
        clearcoatRoughness = 0.35f,
        roughnessScale = 1.0f,
        gloss = 0.18f,
        noiseMode = 3f
    )

    val PAINTED_CRATE = PbrMaterial(
        metallic = 0.0f,
        clearcoat = 0.16f,
        clearcoatRoughness = 0.30f,
        roughnessScale = 0.92f,
        gloss = 0.30f,
        noiseMode = 3f
    )

    val CONCRETE = PbrMaterial(
        metallic = 0.0f,
        clearcoat = 0.04f,
        clearcoatRoughness = 0.40f,
        roughnessScale = 1.02f,
        gloss = 0.28f,
        noiseMode = 4f
    )

    val GLASS_WINDSHIELD = PbrMaterial(
        metallic = 0.06f,
        clearcoat = 1.0f,
        clearcoatRoughness = 0.05f,
        roughnessScale = 0.45f,
        gloss = 0.92f,
        noiseMode = 5f
    )

    val GLASS_EMISSIVE = PbrMaterial(
        metallic = 0.0f,
        clearcoat = 0.85f,
        clearcoatRoughness = 0.08f,
        roughnessScale = 0.50f,
        gloss = 0.85f,
        noiseMode = 5f
    )

    val DRUM_PAINTED = PbrMaterial(
        metallic = 0.56f,
        clearcoat = 0.52f,
        clearcoatRoughness = 0.18f,
        roughnessScale = 0.86f,
        gloss = 0.50f,
        noiseMode = 6f
    )

    val CONTACT_SHADOW = PbrMaterial(
        metallic = 0.0f,
        clearcoat = 0.0f,
        clearcoatRoughness = 1.0f,
        roughnessScale = 1.0f,
        gloss = 0.0f,
        noiseMode = 0f
    )

    val PARTICLE_PLUME = PbrMaterial(
        metallic = 0.0f,
        clearcoat = 0.0f,
        clearcoatRoughness = 0.8f,
        roughnessScale = 1.0f,
        gloss = 0.08f,
        noiseMode = 7f
    )
}

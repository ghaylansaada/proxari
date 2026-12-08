package com.proxari.android.presentation.theme

import androidx.compose.material3.Card
import androidx.compose.ui.graphics.Color

/**
 * **Midnight Horizon** — deep slate bases, sunrise amber primary, periwinkle tunnel accent.
 * Semantic colors align with the provided design spec (success / error / warning / info).
 */

// ── Semantic (dashboard, logs) ────────────────────────────────────────────────
/** Success — proxy active / OK. */
val Green400 = Color(0xFF4ADE80)

/** Error — tunnel failed / refused. */
val Red400 = Color(0xFFFB7185)

/** Warning — rotation / latency. */
val Amber400 = Color(0xFFFACC15)

/** Info — system / general logs. */
val Blue400 = Color(0xFF38BDF8)

/** Scope / network lines — teal distinct from info sky. */
val Teal400 = Color(0xFF2DD4BF)

/** Sessions / SSH–tunnel accent — periwinkle. */
val Purple400 = Color(0xFF818CF8)

/** CONNECT / throughput — warm amber (primary family). */
val Orange400 = Color(0xFFFDBA74)

// ── Surfaces (desaturated navy–charcoal) ───────────────────────────────────────
/** DEBUG / low-emphasis badge (slate, not body text). */
val Grey800 = Color(0xFF475569)

/** Main surface / nav bar. */
val SurfaceDark = Color(0xFF171B22)

/** Deepest window background. */
val BackgroundDark = Color(0xFF0F1115)

/** Cards / elevated [Card] containers. */
val CardBackgroundDark = Color(0xFF212730)

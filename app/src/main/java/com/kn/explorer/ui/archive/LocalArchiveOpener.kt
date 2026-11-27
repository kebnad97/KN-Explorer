package com.kn.explorer.ui.archive

import androidx.compose.runtime.staticCompositionLocalOf
import java.io.File

/** Opens the archive viewer. Provided once in KnApp so any list can open archives. */
val LocalArchiveOpener = staticCompositionLocalOf<(File) -> Unit> { {} }

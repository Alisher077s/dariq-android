@file:OptIn(ExperimentalSharedTransitionApi::class)

package kz.aiu.dariq.design

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier

/** Provided around the route animation; previews and UI tests leave them empty. */
val LocalSharedScope = compositionLocalOf<SharedTransitionScope?> { null }
val LocalRouteScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** The medicine picture that grows from a list card into the details header. */
@Composable
fun Modifier.medicineShared(id: String): Modifier {
    val shared = LocalSharedScope.current ?: return this
    val route = LocalRouteScope.current ?: return this
    if (!motionEnabled()) return this
    val shape = MaterialTheme.shapes.extraLarge
    return with(shared) {
        sharedBounds(rememberSharedContentState("medicine-$id"), route,
            clipInOverlayDuringTransition = OverlayClip(shape))
    }
}

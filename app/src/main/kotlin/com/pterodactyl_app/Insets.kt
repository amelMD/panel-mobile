package com.pterodactyl_app

import android.app.Activity
import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding

/**
 * targetSdk 35 memaksa edge-to-edge di Android 15+: app digambar di belakang
 * status bar dan navigation bar. Tanpa penanganan, header biru ketiban jam
 * dan tombol bawah ketiban gesture bar.
 *
 * Dua fungsi:
 *  - [edgeToEdge]      -> matikan decor fitting, aktifkan gambar penuh.
 *  - [padForInsets]    -> beri padding atas = status bar, bawah = navigation bar.
 *
 * Di OEM yang masih memaksa compat inset (OriginOS, MIUI tertentu), insets
 * dilaporkan 0 sehingga padding tidak dobel dan tampilan tidak berubah.
 */
object Insets {

    /** Panggil sebelum setContentView(). */
    fun edgeToEdge(activity: Activity) {
        WindowCompat.setDecorFitsSystemWindows(activity.window, false)
    }

    /**
     * Padding mengikuti status bar (atas) dan navigation bar (bawah).
     * Padding horizontal milik view tidak disentuh.
     *
     * @param includeTop false bila view sudah ditangani pemanggil lain.
     */
    fun padForInsets(
        view: View,
        includeTop: Boolean = true,
        includeBottom: Boolean = true,
        extraBottom: Int = 0
    ) {
        val basePadding = view.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(view) { v, windowInsets ->
            val bars = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            v.updatePadding(
                top = if (includeTop) bars.top else v.paddingTop,
                bottom = if (includeBottom) bars.bottom + extraBottom + basePadding else v.paddingBottom
            )
            windowInsets
        }
        ViewCompat.requestApplyInsets(view)
    }
}

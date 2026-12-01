package eu.kanade.tachiyomi.widget

import android.content.Context
import android.util.AttributeSet
import android.view.View
import androidx.annotation.Keep
import androidx.core.view.doOnAttach
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.theme.MaterialComponentsViewInflater

/** Set as the theme's `viewInflaterClass`, so lists inflated from any layout fling the same way. */
@Keep
class AppViewInflater : MaterialComponentsViewInflater() {
    override fun createView(context: Context, name: String?, attrs: AttributeSet?): View? =
        when (name) {
            RecyclerView::class.java.name -> RecyclerView(context, attrs).apply {
                // SnapHelper (used by the Material date picker) crashes if a fling listener is already set
                doOnAttach { if (onFlingListener == null) useDecayFling() }
            }

            else -> super.createView(context, name, attrs)
        }
}

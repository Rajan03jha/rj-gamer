package com.rajan03jha.rjgamer

import android.text.method.HideReturnsTransformationMethod
import android.text.method.PasswordTransformationMethod
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout

/** छुपे हुए खाने (API key, secret) के साथ 👁 बटन: दबाएँ तो दिखे, दोबारा दबाएँ तो छुपे */
fun withEye(field: EditText): LinearLayout {
    var shown = false
    val eye = Button(field.context).apply {
        text = "👁"
        textSize = 20f
        contentDescription = "दिखाएँ"
        setOnClickListener {
            shown = !shown
            val cursor = field.selectionEnd
            field.transformationMethod =
                if (shown) HideReturnsTransformationMethod.getInstance() else PasswordTransformationMethod.getInstance()
            if (cursor >= 0) field.setSelection(cursor)
            text = if (shown) "🙈" else "👁"
            contentDescription = if (shown) "छुपाएँ" else "दिखाएँ"
        }
    }
    return LinearLayout(field.context).apply {
        orientation = LinearLayout.HORIZONTAL
        addView(field, LinearLayout.LayoutParams(0, -2, 1f))
        addView(eye, LinearLayout.LayoutParams(-2, -2))
    }
}

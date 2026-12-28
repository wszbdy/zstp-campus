package com.zstp.campus.widget

import android.content.Context
import android.content.Intent
import com.zstp.campus.MainActivity

/** Tapping either schedule widget opens (or brings forward) the app on the Today tab. */
internal fun openTodayIntent(context: Context): Intent =
    Intent(context, MainActivity::class.java)
        .putExtra(MainActivity.EXTRA_OPEN_TAB, MainActivity.TAB_TODAY)
        .addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP,
        )

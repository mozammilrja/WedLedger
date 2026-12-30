package com.wedledger.app.cloud

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w390dp-h844dp-xhdpi", application = android.app.Application::class)
class DrawCloud : CloudDrawing()

package com.wedledger.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The drawing on this computer. Gradle starts a process for each class. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w390dp-h844dp-xhdpi", application = android.app.Application::class)
abstract class Here(part: Int) : Drawing(part)

class DrawScreensA : Here(0)

class DrawScreensB : Here(1)

class DrawScreensC : Here(2)

class DrawScreensD : Here(3)

class DrawScreensE : Here(4)

class DrawScreensF : Here(5)

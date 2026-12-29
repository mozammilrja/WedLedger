package com.wedledger.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.runner.RunWith

/**
 * The drawing on a phone, with Android's own window, fonts and graphics. scripts/shots.sh runs it and fetches the
 * pictures.
 */
@RunWith(AndroidJUnit4::class) abstract class There(part: Int) : Drawing(part)

class ShotsA : There(0)

class ShotsB : There(1)

class ShotsC : There(2)

class ShotsD : There(3)

class ShotsE : There(4)

class ShotsF : There(5)

package com.wedledger.core.ui

import com.wedledger.core.designsystem.Tone
import com.wedledger.core.localization.R

/** Lists that more than one part of the app shows. */
val CREW = ListSpec("crew", R.string.crew, listOf(field(Field.What.TITLE, R.string.crew_name, true), field(Field.What.COUNT, R.string.people, true), field(Field.What.DETAIL, R.string.meal_and_diet), field(Field.What.TIME, R.string.meal_time), field(Field.What.VENDOR, R.string.vendor), field(Field.What.CEREMONY, R.string.ceremony)))
val ISSUES = ListSpec("issues", R.string.issue, listOf(field(Field.What.TITLE, R.string.what_went_wrong, true), field(Field.What.VENDOR, R.string.vendor), field(Field.What.PERSON, R.string.who_sees_to_it), field(Field.What.DETAIL, R.string.note), field(Field.What.AMOUNT, R.string.credit_agreed), field(Field.What.DATE, R.string.date)), listOf(ListState("open", R.string.open_, Tone.WARN), ListState("solved", R.string.resolved, Tone.GOOD, true)))

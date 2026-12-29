package com.wedledger.core.ui

import com.wedledger.core.designsystem.Tone
import com.wedledger.core.localization.R

/** Lists that more than one part of the app shows. */
val CREW =
    ListSpec(
        "crew",
        R.string.crew,
        listOf(
            field(Field.What.TITLE, R.string.crew_name, true),
            field(Field.What.COUNT, R.string.people, true),
            field(Field.What.DETAIL, R.string.meal_and_diet),
            field(Field.What.TIME, R.string.meal_time),
            field(Field.What.VENDOR, R.string.vendor),
            field(Field.What.CEREMONY, R.string.ceremony),
        ),
    )
val ISSUES =
    ListSpec(
        "issues",
        R.string.issue,
        listOf(
            field(Field.What.TITLE, R.string.what_went_wrong, true),
            field(Field.What.VENDOR, R.string.vendor),
            field(Field.What.PERSON, R.string.who_sees_to_it),
            field(Field.What.DETAIL, R.string.note),
            field(Field.What.AMOUNT, R.string.credit_agreed),
            field(Field.What.DATE, R.string.date),
        ),
        listOf(ListState("open", R.string.open_, Tone.WARN), ListState("solved", R.string.resolved, Tone.GOOD, true)),
    )
val RUN =
    ListSpec(
        "run",
        R.string.cue,
        listOf(
            field(Field.What.TITLE, R.string.what_happens, true),
            field(Field.What.TIME, R.string.time, true),
            field(Field.What.PERSON, R.string.responsible),
            field(Field.What.DETAIL, R.string.note),
            field(Field.What.CEREMONY, R.string.ceremony),
        ),
        listOf(
            ListState("planned", R.string.planned, Tone.SOFT),
            ListState("now", R.string.running, Tone.WARN),
            ListState("done", R.string.done, Tone.GOOD, true),
        ),
    )
val CHECK =
    ListSpec(
        "check",
        R.string.checklist_item,
        listOf(
            field(Field.What.TITLE, R.string.what_to_check, true),
            field(Field.What.PERSON, R.string.responsible),
            field(Field.What.CEREMONY, R.string.ceremony),
        ),
        ticks = true,
    )
val STEPS =
    ListSpec(
        "milestones",
        R.string.milestone,
        listOf(
            field(Field.What.TITLE, R.string.milestone, true),
            field(Field.What.DATE, R.string.date, true),
            field(Field.What.DETAIL, R.string.note),
        ),
        listOf(ListState("open", R.string.open_, Tone.SOFT), ListState("done", R.string.done, Tone.GOOD, true)),
    )
/**
 * Kitchens and counters that are kept apart: what may go in, for how many people, who cooks there and at which
 * ceremony.
 */
val ZONES =
    ListSpec(
        "zones",
        R.string.food_zone,
        listOf(
            field(Field.What.TITLE, R.string.zone, true),
            field(Field.What.DETAIL, R.string.rules_of_the_zone),
            field(Field.What.COUNT, R.string.guests),
            field(Field.What.VENDOR, R.string.caterer_),
            field(Field.What.CEREMONY, R.string.ceremony),
            field(Field.What.PERSON, R.string.who_sees_to_it),
        ),
        listOf(ListState("open", R.string.to_check, Tone.WARN), ListState("ok", R.string.separated, Tone.GOOD, true)),
    )

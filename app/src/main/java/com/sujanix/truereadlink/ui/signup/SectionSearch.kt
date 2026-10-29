package com.sujanix.truereadlink.ui.signup

import com.sujanix.truereadlink.data.local.entity.SectionData

/**
 * Section picker on the Register screen. Same text as the old fragment's drop-down:
 * "<section name> <section code>". Typing narrows the list; a section only counts once it is
 * picked from the list.
 */
object SectionSearch {

    fun label(section: SectionData): String = "${section.sectionName} ${section.sectionCode}"

    /** Every section when [query] is blank, otherwise those whose label contains it (any case). */
    fun filter(sections: List<SectionData>, query: String): List<SectionData> {
        val q = query.trim()
        if (q.isEmpty()) return sections
        return sections.filter { label(it).contains(q, ignoreCase = true) }
    }
}

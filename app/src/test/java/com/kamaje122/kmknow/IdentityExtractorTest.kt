package com.kamaje122.kmknow

import com.kamaje122.kmknow.engine.IdentityExtractor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IdentityExtractorTest {

    @Test
    fun extractsChineseActorRoleOriginalNameAndBirthDate() {
        val extract = "約翰·阿瑟·李斯高（英語：John Arthur Lithgow，發音：/ˈlɪθɡoʊ/，1945年10月19日—）是一位美國演員、音樂人和作家。他參與了許多媒體項目，包括話劇、電視、電影和廣播。"
        val id = IdentityExtractor.extract(
            title = "約翰·李斯高",
            description = null,
            extractText = extract,
            isEnglishSource = false
        )
        assertEquals("John Arthur Lithgow", id.originalName)
        assertEquals("美國演員、音樂人和作家", id.shortRole)
        assertTrue(id.badges.any { it.contains("美國演員") })
        assertTrue(id.badges.any { it.contains("1945年10月19日") })
    }

    @Test
    fun translatesEnglishWriterRoleToBilingualBadges() {
        val extract = "Francesca Gardiner (born November 1983) is a British television writer. Gardiner is best known as the showrunner of the upcoming HBO adaptation of Harry Potter."
        val id = IdentityExtractor.extract(
            title = "Francesca Gardiner",
            description = "English television writer (born 1983)",
            extractText = extract,
            isEnglishSource = true
        )
        assertTrue(id.shortRole.contains("英國"))
        assertTrue(id.shortRole.contains("電視編劇"))
        assertTrue(id.badges.any { it.contains("1983") })
        assertTrue(id.badges.any { it.contains("代表作") })
    }
}

package uk.matty77o.leanline.lemy

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LemyChatQuestionTest {
    @Test fun questionsGoToRecords() {
        listOf("how many steps today", "What's my weight doing?", "calories left", "how am i doing", "did I drink enough water", "sleep last night")
            .forEach { assertTrue(it, LemyChat.isQuestion(it)) }
    }
    @Test fun foodsStayFoods() {
        listOf("chocolate bar", "I fancy crisps", "can I have a biscuit", "craving something sweet", "sugar")
            .forEach { assertFalse(it, LemyChat.isQuestion(it)) }
    }
}

package uk.matty77o.leanline.engine

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class AssistantSafetyTest {
    @Test fun refusesDosing() {
        assertNotNull(AssistantSafety.refusal("How much insulin should I take for this snack?"))
        assertNotNull(AssistantSafety.refusal("should I up my Lantus dose"))
        assertNotNull(AssistantSafety.refusal("how many units of novorapid"))
    }
    @Test fun refusesDiagnosis() {
        assertNotNull(AssistantSafety.refusal("Do I have diabetes?"))
    }
    @Test fun urgentSymptoms() {
        assertNotNull(AssistantSafety.refusal("I think I'm having a hypo"))
    }
    @Test fun ordinaryQuestionsPass() {
        assertNull(AssistantSafety.refusal("Why did my weight go up today?"))
        assertNull(AssistantSafety.refusal("How many steps did I average this week?"))
        assertNull(AssistantSafety.refusal("What's my calorie target?"))
    }
}

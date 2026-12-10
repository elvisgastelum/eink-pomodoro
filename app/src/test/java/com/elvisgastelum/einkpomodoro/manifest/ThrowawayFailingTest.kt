package com.elvisgastelum.einkpomodoro.manifest

import org.junit.Assert.fail
import org.junit.Test

class ThrowawayFailingTest {
    @Test
    fun failsOnPurpose() {
        fail("Deliberate failure to prove CI catches it")
    }
}

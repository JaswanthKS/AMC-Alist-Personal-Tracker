package com.alisttracker

import com.alisttracker.data.EmailRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Checks for email sign-in: what counts as an email and a password, and the messages people see. */
class EmailRulesTest {
    @Test fun acceptsRealAddresses() {
        listOf("a@b.co", " person@example.com ", "first.last+alist@mail.example.co.in").forEach { assertNull(it, EmailRules.emailProblem(it)) }
    }

    @Test fun catchesTypos() {
        listOf("", "   ", "person", "person@example", "person@.com", "person@example.", "per son@example.com", "a@b@c.com")
            .forEach { assertNotNull(it, EmailRules.emailProblem(it)) }
    }

    @Test fun newPasswordNeedsEightCharacters() {
        assertNotNull(EmailRules.newPasswordProblem(""))
        assertNotNull(EmailRules.newPasswordProblem("1234567"))
        assertNotNull(EmailRules.newPasswordProblem("          "))
        assertNull(EmailRules.newPasswordProblem("12345678"))
    }

    @Test fun wrongPasswordAndUnknownEmailReadTheSame() {
        val wrong = EmailRules.message("ERROR_WRONG_PASSWORD")
        listOf("ERROR_USER_NOT_FOUND", "ERROR_INVALID_CREDENTIAL", "ERROR_INVALID_LOGIN_CREDENTIALS").forEach { assertEquals(wrong, EmailRules.message(it)) }
    }

    @Test fun unknownErrorsKeepAShortCode() {
        assertTrue(EmailRules.message("ERROR_SOMETHING_NEW").contains("something_new"))
        assertFalse(EmailRules.message("ERROR_SOMETHING_NEW").contains("ERROR_"))
    }
}

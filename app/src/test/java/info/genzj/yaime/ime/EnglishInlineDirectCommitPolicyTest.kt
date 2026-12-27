package info.genzj.yaime.ime

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EnglishInlineDirectCommitPolicyTest {

    @Test
    fun detectsUrlEmailAndPathTokens() {
        assertTrue(EnglishInlineDirectCommitPolicy.isInsideLiteralToken("https:"))
        assertTrue(EnglishInlineDirectCommitPolicy.isInsideLiteralToken("https://"))
        assertTrue(EnglishInlineDirectCommitPolicy.isInsideLiteralToken("https://www"))
        assertTrue(EnglishInlineDirectCommitPolicy.isInsideLiteralToken("https://www."))
        assertTrue(EnglishInlineDirectCommitPolicy.isInsideLiteralToken("https://www.test."))
        assertTrue(EnglishInlineDirectCommitPolicy.isInsideLiteralToken("https://www.test.co"))
        assertTrue(EnglishInlineDirectCommitPolicy.isInsideLiteralToken("Visit https://www."))
        assertTrue(EnglishInlineDirectCommitPolicy.isInsideLiteralToken("alice@"))
        assertTrue(EnglishInlineDirectCommitPolicy.isInsideLiteralToken("alice@gmail."))
        assertTrue(EnglishInlineDirectCommitPolicy.isInsideLiteralToken("a/b"))
        assertTrue(EnglishInlineDirectCommitPolicy.isInsideLiteralToken("foo?bar=baz&x"))
        assertTrue(EnglishInlineDirectCommitPolicy.isInsideLiteralToken("snake_"))
        assertTrue(EnglishInlineDirectCommitPolicy.isInsideLiteralToken("Hello."))
    }

    @Test
    fun ignoresPlainWordsSpacesAndExcludedPunctuation() {
        assertFalse(EnglishInlineDirectCommitPolicy.isInsideLiteralToken(null))
        assertFalse(EnglishInlineDirectCommitPolicy.isInsideLiteralToken(""))
        assertFalse(EnglishInlineDirectCommitPolicy.isInsideLiteralToken("hello"))
        assertFalse(EnglishInlineDirectCommitPolicy.isInsideLiteralToken("https://www.test.com "))
        assertFalse(EnglishInlineDirectCommitPolicy.isInsideLiteralToken("https://www.test.com\n"))
        assertFalse(EnglishInlineDirectCommitPolicy.isInsideLiteralToken("don'"))
        assertFalse(EnglishInlineDirectCommitPolicy.isInsideLiteralToken("it’"))
        assertFalse(EnglishInlineDirectCommitPolicy.isInsideLiteralToken("\""))
        assertFalse(EnglishInlineDirectCommitPolicy.isInsideLiteralToken("("))
        assertFalse(EnglishInlineDirectCommitPolicy.isInsideLiteralToken("["))
        assertFalse(EnglishInlineDirectCommitPolicy.isInsideLiteralToken("well-"))
        assertFalse(EnglishInlineDirectCommitPolicy.isInsideLiteralToken("hello,"))
        assertFalse(EnglishInlineDirectCommitPolicy.isInsideLiteralToken("wait!"))
        assertFalse(EnglishInlineDirectCommitPolicy.isInsideLiteralToken("a;"))
    }
}

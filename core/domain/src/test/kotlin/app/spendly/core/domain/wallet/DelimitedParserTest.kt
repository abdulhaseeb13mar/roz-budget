package app.spendly.core.domain.wallet

import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test

class DelimitedParserTest {
    private fun parse(s: String) = DelimitedParser.parse(s, ';').map { it.fields }

    @Test fun simpleRowsWithBomAndCrlf() {
        assertThat(parse("\uFEFFa;b;c\r\n1;2;3\r\n")).containsExactly(listOf("a", "b", "c"), listOf("1", "2", "3")).inOrder()
    }

    @Test fun emptyFieldsAreKept() {
        assertThat(parse("a;;c;\n")).containsExactly(listOf("a", "", "c", ""))
    }

    @Test fun quotedFieldsWithDelimitersQuotesAndNewlines() {
        val rows = DelimitedParser.parse("note;x\n\"a;b\";\"say \"\"hi\"\"\"\n\"line1\nline2\";z\nlast;row", ';')
        assertThat(rows.map { it.fields }).containsExactly(
            listOf("note", "x"),
            listOf("a;b", "say \"hi\""),
            listOf("line1\nline2", "z"),
            listOf("last", "row"),
        ).inOrder()
        assertThat(rows.map { it.line }).containsExactly(1, 2, 3, 5).inOrder()
    }

    @Test fun blankLinesAreSkippedAndNoTrailingNewlineIsFine() {
        assertThat(parse("a;b\n\n1;2")).containsExactly(listOf("a", "b"), listOf("1", "2")).inOrder()
    }

    @Test fun malformedQuotesAreReported() {
        assertThrows(DelimitedParser.MalformedException::class.java) { parse("a;\"unterminated\n") }
        assertThrows(DelimitedParser.MalformedException::class.java) { parse("a;b\"c\n") }
    }
}

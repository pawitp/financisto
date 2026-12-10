package ru.orangesoftware.financisto.utils;

import org.junit.Test;

import ru.orangesoftware.financisto.model.Category;

import static ru.orangesoftware.financisto.utils.TransactionTitleUtils.generateTransactionTitle;

import static org.junit.Assert.*;

public class TransactionTitleUtilsTest {

    @Test
    public void should_generate_title_for_regular_transactions() {
        assertEquals("", generateTransactionTitle(sb(), null, null, Category.NO_CATEGORY_ID, null));
        assertEquals("Note", generateTransactionTitle(sb(), "Note", null, Category.NO_CATEGORY_ID, null));
        assertEquals("Location", generateTransactionTitle(sb(), null, "Location", Category.NO_CATEGORY_ID, null));
        assertEquals("Category", generateTransactionTitle(sb(), null, null, Category.NO_CATEGORY_ID, "Category"));
        assertEquals("Location: Note", generateTransactionTitle(sb(), "Note", "Location", Category.NO_CATEGORY_ID, null));
        assertEquals("Category (Location)", generateTransactionTitle(sb(), null, "Location", Category.NO_CATEGORY_ID, "Category"));
        assertEquals("Category (Note)", generateTransactionTitle(sb(), "Note", null, Category.NO_CATEGORY_ID, "Category"));
    }

    @Test
    public void should_generate_title_for_a_split() {
        assertEquals("[Split...]", generateTransactionTitle(sb(), null, null, Category.SPLIT_CATEGORY_ID, "[Split...]"));
        assertEquals("[...] Note", generateTransactionTitle(sb(), "Note", null, Category.SPLIT_CATEGORY_ID, "[Split...]"));
        assertEquals("[...] Location", generateTransactionTitle(sb(), null, "Location", Category.SPLIT_CATEGORY_ID, "[Split...]"));
        assertEquals("[...] Location: Note", generateTransactionTitle(sb(), "Note", "Location", Category.SPLIT_CATEGORY_ID, "[Split...]"));
    }

    private StringBuilder sb() {
        return new StringBuilder();
    }

}

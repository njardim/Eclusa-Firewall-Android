package com.cristallumnis.eclusa;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import android.app.LocaleConfig;
import android.content.Context;
import android.content.res.Configuration;
import android.os.LocaleList;
import android.text.Annotation;
import android.text.Spanned;
import android.view.View;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = {34, 37})
public class TranslationTest {

    private static final String[] LANGUAGES = {
            "ar", "az", "be", "bg", "bn", "bs", "ca", "cs", "da", "de", "el", "es", "et", "fi", "fr", "ga",
            "hi", "hr", "hu", "hy", "id", "is", "it", "ja", "ka", "lb", "lt", "lv", "mk", "mr", "mt", "nb",
            "nl", "pl", "pt", "ro", "ru", "sk", "sl", "sq", "sr", "sv", "te", "tr", "uk", "ur", "vi", "zh"};

    /** Gradle puts the list that it generates in the manifest of the app, but not in the one that we get. */
    static void listLanguages() {
        ReflectionHelpers.callInstanceMethod(RuntimeEnvironment.getApplication().getApplicationInfo(),
                "setLocaleConfigRes", ReflectionHelpers.ClassParameter.from(int.class, R.xml._generated_res_locale_config));
    }

    private static Context phoneIn(String language) {
        Context app = RuntimeEnvironment.getApplication();
        Configuration configuration = new Configuration(app.getResources().getConfiguration());
        configuration.setLocale(Locale.forLanguageTag(language));
        return app.createConfigurationContext(configuration);
    }

    @Test
    public void everyLanguageHasAllTexts() throws Exception {
        Context english = phoneIn("en");
        for (String language : LANGUAGES) {
            Context context = phoneIn(language);
            assertNotEquals(language, english.getString(R.string.enable_firewall_message),
                    context.getString(R.string.enable_firewall_message));
            assertEquals(3, context.getResources().getStringArray(R.array.sortOptionsNew).length);
            for (Field field : R.string.class.getFields()) {
                assertFalse(language + " " + field.getName(), context.getString(field.getInt(null)).trim().isEmpty());
            }
        }
    }

    /** A wrong placeholder would crash the app, or hide which app it is about. */
    @Test
    public void namesAppearInTheMessages() {
        for (String language : LANGUAGES) {
            for (int text : new int[]{R.string.push_service_block, R.string.notify_firewall_fail2}) {
                assertTrue(language, String.format(phoneIn(language).getString(text), "Some App").contains("Some App"));
            }
        }
    }

    @Test
    public void everyLanguageSaysThatTheLogsAreOff() {
        for (String language : LANGUAGES) {
            String level = phoneIn(language).getString(R.string.log_level_off);
            assertTrue(level, level.matches("0 \\(.+\\)"));
            assertFalse(level, level.contains("OFF"));
            if (!language.equals("ka")) { // Georgian has capitals, but hardly uses them
                assertEquals(level.toUpperCase(Locale.forLanguageTag(language)), level);
            }
        }
        assertEquals("0 (OFF)", phoneIn("en").getString(R.string.log_level_off));
    }

    /** It explains the two buttons, so it has to call them by their names. */
    @Test
    public void explanationOfDnsNamesTheButtons() {
        List<String> languages = new ArrayList<>(Arrays.asList(LANGUAGES));
        languages.add("en");
        for (String language : languages) {
            Context context = phoneIn(language);
            String[] parts = context.getString(R.string.dns_info).split("\n\n");
            assertEquals(language, 3, parts.length);
            assertTrue(language, parts[0].startsWith(context.getString(R.string.dialog_block)));
            assertTrue(language, parts[1].startsWith(context.getString(R.string.dialog_allow)));
            assertTrue(language, parts[2].contains(context.getString(R.string.dialog_block)));
        }
    }

    /** The list shows that part in the color of a blocked app. */
    @Test
    public void everyLanguageMarksTheWordBlocked() {
        List<String> languages = new ArrayList<>(Arrays.asList(LANGUAGES));
        languages.add("en");
        for (String language : languages) {
            Spanned text = (Spanned) phoneIn(language).getText(R.string.push_service_blocked);
            Annotation[] marks = text.getSpans(0, text.length(), Annotation.class);
            assertEquals(language, 1, marks.length);
            assertEquals(language, 0, text.getSpanStart(marks[0]));
            assertTrue(language, text.getSpanEnd(marks[0]) > 1);
            assertTrue(language, text.getSpanEnd(marks[0]) < text.length() / 2 + 2);
        }
    }

    /** The user can only choose the ones that Android knows about. */
    @Test
    public void androidKnowsEveryLanguage() {
        listLanguages();
        LocaleList known = new LocaleConfig(RuntimeEnvironment.getApplication()).getSupportedLocales();
        Set<String> codes = new TreeSet<>();
        for (int i = 0; i < known.size(); i++) {
            codes.add(known.get(i).toLanguageTag());
        }
        Set<String> expected = new TreeSet<>(Arrays.asList(LANGUAGES));
        expected.add("en");
        assertEquals(expected, codes);
    }

    /** There is one translation of each language, for every country. */
    @Test
    public void otherCountriesGetTheSameLanguage() {
        for (String[] pair : new String[][]{{"pt-BR", "pt"}, {"es-MX", "es"}, {"fr-CA", "fr"}, {"zh-CN", "zh"}}) {
            assertEquals(phoneIn(pair[1]).getString(R.string.dialog_blockAll),
                    phoneIn(pair[0]).getString(R.string.dialog_blockAll));
        }
    }

    @Test
    public void arabicAndUrduReadFromRightToLeft() {
        for (String language : new String[]{"ar", "ur"}) {
            assertEquals(View.LAYOUT_DIRECTION_RTL,
                    phoneIn(language).getResources().getConfiguration().getLayoutDirection());
        }
        assertTrue((RuntimeEnvironment.getApplication().getApplicationInfo().flags
                & android.content.pm.ApplicationInfo.FLAG_SUPPORTS_RTL) != 0);
    }
}

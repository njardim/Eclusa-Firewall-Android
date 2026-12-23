package com.cristallumnis.eclusa;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.res.Configuration;
import android.view.View;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.lang.reflect.Field;
import java.util.Locale;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = {24, 37})
public class TranslationTest {

    private static final String[] LANGUAGES = {
            "ar", "az", "be", "bg", "bn", "bs", "ca", "cs", "da", "de", "el", "es", "et", "fi", "fr", "ga",
            "hi", "hr", "hu", "hy", "id", "is", "it", "ja", "ka", "lb", "lt", "lv", "mk", "mr", "mt", "nb",
            "nl", "pl", "pt", "ro", "ru", "sk", "sl", "sq", "sr", "sv", "te", "tr", "uk", "ur", "vi", "zh"};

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
            for (int text : new int[]{R.string.push_service_block, R.string.dialog_toggleAll_push,
                    R.string.notify_firewall_fail2}) {
                assertTrue(language, String.format(phoneIn(language).getString(text), "Some App").contains("Some App"));
            }
        }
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

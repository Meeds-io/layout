/**
 * This file is part of the Meeds project (https://meeds.io/).
 *
 * Copyright (C) 2026 Meeds Association contact@meeds.io
 *
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public
 * License as published by the Free Software Foundation; either
 * version 3 of the License, or (at your option) any later version.
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with this program; if not, write to the Free Software Foundation,
 * Inc., 51 Franklin Street, Fifth Floor, Boston, MA 02110-1301, USA.
 */
package io.meeds.layout.service.injection;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.List;
import java.util.ListResourceBundle;
import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import org.exoplatform.services.resources.LocaleConfig;
import org.exoplatform.services.resources.LocaleConfigService;

public class LayoutTranslationImportServiceTest {

  private static final String KEY = "layout.sectionTemplate.test.button";

  @Test
  public void aKeyIsGivenInEnglishAndInEachLanguageThatTranslatesIt() {
    LayoutTranslationImportService service = newService(Map.of(Locale.ENGLISH, "Watch more videos",
                                                               Locale.FRENCH, "Voir plus de vidéos",
                                                               Locale.of("pt", "BR"), "Ver mais vídeos",
                                                               Locale.of("pt", "PT"), "Ver mais vídeos (PT)",
                                                               Locale.GERMAN, "Watch more videos",
                                                               Locale.of("ma"), "Not a platform language"),
                                                        Locale.ENGLISH,
                                                        Locale.FRENCH,
                                                        Locale.of("pt", "BR"),
                                                        Locale.of("pt", "PT"),
                                                        Locale.GERMAN,
                                                        Locale.ITALIAN,
                                                        Locale.of("ma"));
    // German falls back to the English text and Italian has no bundle text: no
    // entry for them; each Portuguese is keyed as a page sends its language
    assertEquals(Map.of("en",
                        "Watch more videos",
                        "fr",
                        "Voir plus de vidéos",
                        "pt-BR",
                        "Ver mais vídeos",
                        "pt-PT",
                        "Ver mais vídeos (PT)"),
                 service.getTranslations(KEY));
  }

  @Test
  public void thePlatformLanguagesAreGivenAsAPageSendsThem() {
    LayoutTranslationImportService service = newService(Map.of(), Locale.ENGLISH, Locale.of("pt", "BR"), Locale.of("ma"));
    assertEquals(List.of("en", "pt-BR"), service.getLanguages());
  }

  @Test
  public void aKeyWithNoEnglishTextHasNoTranslation() {
    LayoutTranslationImportService service = newService(Map.of(Locale.FRENCH, "Voir plus"), Locale.ENGLISH, Locale.FRENCH);
    assertTrue(service.getTranslations(KEY).isEmpty());
  }

  private LayoutTranslationImportService newService(Map<Locale, String> texts, Locale... locales) {
    LayoutTranslationImportService service = new LayoutTranslationImportService() {
      @Override
      protected ResourceBundle getResourceBundle(Locale locale) {
        String text = texts.get(locale);
        return new ListResourceBundle() {
          @Override
          protected Object[][] getContents() {
            return text == null ? new Object[0][] : new Object[][] { { KEY, text } };
          }
        };
      }
    };
    LocaleConfigService localeConfigService = mock(LocaleConfigService.class);
    List<LocaleConfig> configs = Arrays.stream(locales).map(locale -> {
      LocaleConfig config = mock(LocaleConfig.class);
      when(config.getLocale()).thenReturn(locale);
      return config;
    }).toList();
    when(localeConfigService.getLocalConfigs()).thenReturn(configs);
    ReflectionTestUtils.setField(service, "localeConfigService", localeConfigService);
    return service;
  }

}

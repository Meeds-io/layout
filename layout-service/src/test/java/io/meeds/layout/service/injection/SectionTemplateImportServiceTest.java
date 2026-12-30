/**
 * This file is part of the Meeds project (https://meeds.io/).
 *
 * Copyright (C) 2020 - 2025 Meeds Association contact@meeds.io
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

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import org.exoplatform.commons.api.settings.SettingService;
import org.exoplatform.commons.api.settings.SettingValue;
import org.exoplatform.container.configuration.ConfigurationManager;
import org.exoplatform.social.attachment.AttachmentService;

import io.meeds.layout.model.SectionTemplate;
import io.meeds.layout.model.SectionTemplateDescriptor;
import io.meeds.layout.plugin.SectionTemplateDatabindPlugin;
import io.meeds.layout.service.LayoutAclService;
import io.meeds.layout.service.PortletService;
import io.meeds.layout.service.SectionTemplateService;
import io.meeds.layout.util.JsonUtils;

@ExtendWith(MockitoExtension.class)
public class SectionTemplateImportServiceTest {

  @Mock
  private LayoutAclService               layoutAclService;

  @Mock
  private LayoutTranslationImportService layoutTranslationService;

  @Mock
  private AttachmentService              attachmentService;

  @Mock
  private SectionTemplateService         sectionTemplateService;

  @Mock
  private PortletService                 portletService;

  @Mock
  private SettingService                 settingService;

  @Mock
  private ConfigurationManager           configurationManager;

  @Mock
  private SectionTemplateDatabindPlugin  sectionTemplateDatabindPlugin;

  // Built with no Spring context, which would start an import in another thread
  // on the mocks that the tests stub
  @InjectMocks
  private SectionTemplateImportService   sectionTemplateImportService;

  @BeforeEach
  void setUp() {
    ReflectionTestUtils.setField(sectionTemplateImportService, "sectionTemplateImportVersion", 1L);
  }

  @Test
  public void init() {
    assertDoesNotThrow(() -> sectionTemplateImportService.init(),
                       "Shouldn't stop the container initialization if section templates import fails");
    assertDoesNotThrow(() -> sectionTemplateImportService.importSectionTemplates(),
                       "Shouldn't stop the container initialization if section templates import fails");
  }

  @Test
  public void aShippedTemplateWithNoBackgroundImageIsStoredAsWritten() {
    String content = "{\"template\":\"FlexContainer\",\"children\":[{\"template\":\"CellContainer\"}]}";

    assertEquals(content, sectionTemplateImportService.toStoredContent(content));
    verifyNoInteractions(sectionTemplateDatabindPlugin);
  }

  @Test
  public void theBackgroundImageAShippedTemplateEmbedsIsStored() {
    String image = "aW1hZ2U=";
    String content = "{\"template\":\"FlexContainer\",\"children\":[{\"template\":\"CellContainer\",\"backgroundImage\":\""
        + image + "\"}]}";
    String storedContent = "{\"template\":\"FlexContainer\"}";
    when(sectionTemplateDatabindPlugin.storeSectionContent(any())).thenReturn(storedContent);

    assertEquals(storedContent, sectionTemplateImportService.toStoredContent(content));
    verify(sectionTemplateDatabindPlugin).storeSectionContent(argThat(section -> image.equals(section.getChildren()
                                                                                                     .getFirst()
                                                                                                     .getBackgroundImage())));
  }

  @Test
  @SuppressWarnings("unchecked")
  public void aButtonLabelKeyIsGivenInEachLanguageThatTranslatesIt() {
    when(layoutTranslationService.getTranslations("k.button")).thenReturn(translations("en", "Watch more videos",
                                                                                       "fr", "Voir plus de vidéos",
                                                                                       "pt", "Ver mais vídeos"));
    when(layoutTranslationService.getLanguages()).thenReturn(List.of("en", "fr", "pt", "de"));
    String content = section("{\"type\":\"button\",\"settings\":{\"label\":{\"en\":\"i18n:k.button\"},\"style\":\"outline\"}}");

    Map<String, Object> settings = (Map<String, Object>) dataInit(sectionTemplateImportService.translateTexts(content)).get("settings");

    // German has no translation: its readers get the English text, as a template's name
    assertEquals(Map.of("en", "Watch more videos", "fr", "Voir plus de vidéos", "pt", "Ver mais vídeos", "de", "Watch more videos"),
                 settings.get("label"));
    assertEquals("outline", settings.get("style"));
  }

  @Test
  public void aPageKeyKeepsItsDefaultEntryInEnglishWithNoEnglishCopy() {
    when(layoutTranslationService.getTranslations("k.text")).thenReturn(translations("en", "<h2>Title</h2>",
                                                                                     "fr", "<h2>Titre</h2>"));
    String content = section("{\"pages\":{\"\":\"i18n:k.text\"}}");

    // Not read for a page's text: with it, a copy in German would show
    lenient().when(layoutTranslationService.getLanguages()).thenReturn(List.of("en", "fr", "de"));

    Map<String, Object> data = dataInit(sectionTemplateImportService.translateTexts(content));

    assertEquals(Map.of("", "<h2>Title</h2>", "fr", "<h2>Titre</h2>"), data.get("pages"));
  }

  @Test
  public void aKeyWithNoEnglishTextIsShownAsTheKey() {
    when(layoutTranslationService.getTranslations("k.missing")).thenReturn(Map.of());
    String content = section("{\"pages\":{\"\":\"i18n:k.missing\"}}");

    assertEquals(Map.of("", "k.missing"), dataInit(sectionTemplateImportService.translateTexts(content)).get("pages"));
  }

  @Test
  public void aContentWithNoKeyIsLeftAsWritten() {
    String plainText = section("{\"pages\":{\"\":\"<p>Hello</p>\"}}");
    String notJson = "{\"template\":\"FlexContainer\",\"children\":[{\"contentId\":\"content/Image\",\"preferences\":[{\"name\":\"data.init\",\"value\":\"i18n:UklGR\"}]}]}";
    String otherPreference = "{\"template\":\"FlexContainer\",\"children\":[{\"contentId\":\"content/Button\",\"preferences\":[{\"name\":\"title\",\"value\":\"{\\\"en\\\":\\\"i18n:k\\\"}\"}]}]}";

    assertEquals(plainText, sectionTemplateImportService.translateTexts(plainText));
    assertEquals(notJson, sectionTemplateImportService.translateTexts(notJson));
    assertEquals(otherPreference, sectionTemplateImportService.translateTexts(otherPreference));
    verifyNoInteractions(layoutTranslationService);
  }

  @Test
  @SuppressWarnings("unchecked")
  public void anImportedOrRestoredTemplateIsSavedWithItsTextsTranslated() {
    when(layoutTranslationService.getTranslations("k.button")).thenReturn(translations("en", "Learn more", "fr", "En savoir plus"));
    when(sectionTemplateService.createSectionTemplate(any())).thenAnswer(invocation -> invocation.getArgument(0));
    SectionTemplateDescriptor descriptor = new SectionTemplateDescriptor();
    descriptor.setContent(section("{\"settings\":{\"label\":{\"en\":\"i18n:k.button\"}}}"));

    SectionTemplate saved = sectionTemplateImportService.saveSectionTemplate(descriptor, 0);

    assertEquals(Map.of("en", "Learn more", "fr", "En savoir plus"),
                 ((Map<String, Object>) dataInit(saved.getContent()).get("settings")).get("label"));
  }

  @Test
  public void aRestoreSavesTheShippedTemplateAndForgetsTheBundlesItRead() throws Exception {
    when(layoutAclService.isAdministrator("root")).thenReturn(true);
    SectionTemplate template = new SectionTemplate();
    template.setId(5);
    template.setSystem(true);
    when(sectionTemplateService.getSectionTemplate(5)).thenReturn(template);
    SectionTemplateDescriptor descriptor = new SectionTemplateDescriptor();
    descriptor.setNameId("textAndVideo");
    descriptor.setContent(section("{\"settings\":{\"label\":{\"en\":\"i18n:k.button\"}}}"));
    ReflectionTestUtils.setField(sectionTemplateImportService,
                                                               "sectionTemplateDescriptors",
                                                               List.of(descriptor));
    doReturn(SettingValue.create("5")).when(settingService).get(any(), any(), eq("textAndVideo"));
    when(layoutTranslationService.getTranslations("k.button")).thenReturn(translations("en", "Learn more"));

    sectionTemplateImportService.restoreSectionTemplate(5, "root");

    verify(sectionTemplateService).updateSectionTemplate(argThat(saved -> saved.getContent().contains("Learn more")));
    verify(layoutTranslationService).clearBundles();
  }

  private static String section(String dataInit) {
    return JsonUtils.toJsonString(Map.of("template",
                                         "FlexContainer",
                                         "children",
                                         List.of(Map.of("template",
                                                                  "CellContainer",
                                                                  "children",
                                                                  List.of(Map.of("contentId",
                                                                                           "content/Button",
                                                                                           "preferences",
                                                                                           List.of(Map.of("name",
                                                                                                                    "data.init",
                                                                                                                    "value",
                                                                                                                    dataInit))))))));
  }

  @SuppressWarnings("unchecked")
  private static Map<String, Object> dataInit(String content) {
    Map<String, Object> section = JsonUtils.fromJsonString(content, Map.class);
    Map<String, Object> cell = ((List<Map<String, Object>>) section.get("children")).get(0);
    Map<String, Object> window = ((List<Map<String, Object>>) cell.get("children")).get(0);
    Map<String, Object> preference = ((List<Map<String, Object>>) window.get("preferences")).get(0);
    return JsonUtils.fromJsonString((String) preference.get("value"), Map.class);
  }

  private static Map<String, String> translations(String... languageAndTexts) {
    Map<String, String> translations = new LinkedHashMap<>();
    for (int i = 0; i < languageAndTexts.length; i += 2) {
      translations.put(languageAndTexts[i], languageAndTexts[i + 1]);
    }
    return translations;
  }

}

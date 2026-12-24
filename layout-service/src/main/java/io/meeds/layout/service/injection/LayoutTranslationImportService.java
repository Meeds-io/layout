/**
 * This file is part of the Meeds project (https://meeds.io/).
 *
 * Copyright (C) 2020 - 2024 Meeds Association contact@meeds.io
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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import org.exoplatform.container.PortalContainer;
import org.exoplatform.services.log.ExoLogger;
import org.exoplatform.services.log.Log;
import org.exoplatform.services.resources.LocaleConfig;
import org.exoplatform.services.resources.LocaleConfigService;
import org.exoplatform.services.resources.ResourceBundleService;

import io.meeds.common.ContainerTransactional;
import io.meeds.social.translation.service.TranslationService;

import jakarta.annotation.PreDestroy;
import lombok.SneakyThrows;

@Component
public class LayoutTranslationImportService {

  private static final Log            LOG                  = ExoLogger.getLogger(LayoutTranslationImportService.class);

  @Autowired
  private TranslationService          translationService;

  @Autowired
  private LocaleConfigService         localeConfigService;

  @Autowired
  private ResourceBundleService       resourceBundleService;

  private Map<String, List<Runnable>> postImportProcessors = new ConcurrentHashMap<>();

  private Map<Locale, ResourceBundle> bundles              = new ConcurrentHashMap<>();

  private ExecutorService             executorService      = Executors.newFixedThreadPool(1);

  @PreDestroy
  protected void destroy() {
    executorService.shutdownNow();
  }

  public void saveTranslationLabels(String objectType,
                                    long objectId,
                                    String fieldName,
                                    Map<String, String> labels,
                                    boolean isRichText) {
    // Make Heavy processing made at the end or import process
    postImportProcessors.computeIfAbsent(objectType, k -> new ArrayList<>())
                        .add(() -> saveTranslationLabelsForAllLanguages(objectType,
                                                                        objectId,
                                                                        fieldName,
                                                                        labels,
                                                                        getI18NLabel(labels.get("en"), Locale.ENGLISH),
                                                                        isRichText));
  }

  /**
   * @return the platform languages as a reader's page sends them
   */
  public List<String> getLanguages() {
    return localeConfigService.getLocalConfigs()
                              .stream()
                              .map(LocaleConfig::getLocale)
                              .filter(locale -> !StringUtils.equals(locale.toLanguageTag(), "ma"))
                              .map(this::getPageLanguage)
                              .distinct()
                              .toList();
  }

  /**
   * Forgets the bundles read since the last import, once a template is
   * restored out of an import
   */
  public void clearBundles() {
    bundles.clear();
  }

  public void postImport(String objectType) {
    List<Runnable> runnables = postImportProcessors.get(objectType);
    if (runnables != null) {
      runnables.forEach(executorService::execute);
      postImportProcessors.remove(objectType);
    }
    bundles.clear();
  }

  /**
   * Gives the texts an i18n key has in the platform languages, keyed by the
   * language as a reader's page sends it, its country appended when it has one
   * ("fr", "pt-BR"): the English text under "en", then each language whose text
   * differs from it. A language whose bundle gives the English text has no
   * entry, so that its readers get the content's own fallback.
   *
   * @param  i18nKey the key of the locale.portlet.Portlets and
   *                   locale.portlet.LayoutEditor bundles
   * @return         the texts by language, empty when no English text exists
   *                 for the key
   */
  public Map<String, String> getTranslations(String i18nKey) {
    Map<String, String> translations = new LinkedHashMap<>();
    String englishText = getBundleText(i18nKey, Locale.ENGLISH);
    if (englishText == null) {
      return translations;
    }
    translations.put(Locale.ENGLISH.getLanguage(), englishText);
    localeConfigService.getLocalConfigs()
                       .stream()
                       .map(LocaleConfig::getLocale)
                       .filter(locale -> !StringUtils.equals(locale.toLanguageTag(), "ma"))
                       .forEach(locale -> {
                         String text = getBundleText(i18nKey, locale);
                         if (text != null && !text.equals(englishText)) {
                           translations.put(getPageLanguage(locale), text);
                         }
                       });
    return translations;
  }

  @SneakyThrows
  @ContainerTransactional
  private void saveTranslationLabelsForAllLanguages(String objectType,
                                                    long objectId,
                                                    String fieldName,
                                                    Map<String, String> labels,
                                                    String defaultLabel,
                                                    boolean isRichText) {
    String i18nKey = labels.get("en");
    Map<Locale, String> translations = new HashMap<>();
    localeConfigService.getLocalConfigs()
                       .stream()
                       .filter(config -> !StringUtils.equals(config.getLocale().toLanguageTag(), "ma"))
                       .forEach(config -> translations.put(config.getLocale(),
                                                           getI18NLabel(i18nKey,
                                                                        config.getLocale(),
                                                                        defaultLabel)));
    translationService.saveTranslationLabels(objectType,
                                             objectId == 0 ? null : String.valueOf(objectId),
                                             fieldName,
                                             translations,
                                             isRichText);
  }
  
  private String getI18NLabel(String label, Locale locale) {
    return getI18NLabel(label, locale, null);
  }

  private String getI18NLabel(String label, Locale locale, String defaultLabel) {
    String text = getBundleText(label, locale);
    if (text != null) {
      return text;
    }
    return defaultLabel == null ? label : defaultLabel;
  }

  private String getPageLanguage(Locale locale) {
    return StringUtils.isBlank(locale.getCountry()) ? locale.getLanguage() : locale.getLanguage() + "-" + locale.getCountry();
  }

  private String getBundleText(String key, Locale locale) {
    try {
      ResourceBundle resourceBundle = getResourceBundle(locale);
      if (resourceBundle != null && resourceBundle.containsKey(key)) {
        return resourceBundle.getString(key);
      }
    } catch (Exception e) {
      LOG.debug("Resource Bundle not found with locale {}", locale, e);
    }
    return null;
  }

  protected ResourceBundle getResourceBundle(Locale locale) {
    return bundles.computeIfAbsent(locale,
                                   l -> resourceBundleService.getResourceBundle(new String[] { "locale.portlet.Portlets",
                                                                                               "locale.portlet.LayoutEditor" },
                                                                                l,
                                                                                PortalContainer.getInstance()
                                                                                               .getPortalClassLoader()));
  }

}

/**
 * This file is part of the Meeds project (https://meeds.io/).
 *
 * Copyright (C) 2020 - 2026 Meeds Association contact@meeds.io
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
package io.meeds.layout.service;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

import org.apache.commons.collections4.MapUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.stereotype.Service;

import org.exoplatform.portal.mop.page.PageKey;
import org.exoplatform.services.log.ExoLogger;
import org.exoplatform.services.log.Log;

import io.meeds.layout.plugin.PageExtensionDataPlugin;
import io.meeds.layout.util.JsonUtils;

/**
 * Carries the data add-ons hold about a page, through their
 * {@link PageExtensionDataPlugin}, in the content of a page template and in the
 * archive of a site template
 */
@Service
public class PageExtensionDataService implements ApplicationContextAware {

  /** The property of a stored layout, as LayoutModel names it */
  public static final String EXTENSION_DATA = "extensionData";

  private static final Log   LOG            = ExoLogger.getLogger(PageExtensionDataService.class);

  private ApplicationContext applicationContext;

  @Override
  public void setApplicationContext(ApplicationContext applicationContext) {
    this.applicationContext = applicationContext;
  }

  /**
   * @param  pageKey a page
   * @return         the data of each plugin that holds some, by plugin name; null
   *                 when there is none
   */
  public Map<String, String> exportData(PageKey pageKey) {
    Map<String, String> data = new LinkedHashMap<>();
    getPlugins().forEach(plugin -> {
      String pluginData = plugin.exportData(pageKey);
      if (StringUtils.isNotBlank(pluginData)) {
        data.put(plugin.getName(), pluginData);
      }
    });
    return data.isEmpty() ? null : data;
  }

  /**
   * Writes the exported data on a page made from it. The page is stored
   * already: the failure of a plugin is logged and leaves the page without that
   * plugin's data.
   *
   * @param pageKey  the page made
   * @param data     the data by plugin name, null when there is none
   * @param username the user who makes the page
   */
  public void importData(PageKey pageKey, Map<String, String> data, String username) {
    if (MapUtils.isEmpty(data)) {
      return;
    }
    getPlugins().forEach(plugin -> {
      String pluginData = data.get(plugin.getName());
      if (StringUtils.isNotBlank(pluginData)) {
        try {
          plugin.importData(pageKey, pluginData, username);
        } catch (Exception e) {
          LOG.warn("Data '{}' could not be written on page {}", plugin.getName(), pageKey.format(), e);
        }
      }
    });
  }

  /**
   * @param  content a page template's content
   * @param  pageKey the page the template is made from
   * @return         the content with the data of that page
   */
  public String addPageData(String content, PageKey pageKey) {
    return setData(content, exportData(pageKey));
  }

  /**
   * The editor of a template sends its layout only: the data the stored content
   * holds is kept unless the new content brings its own.
   *
   * @param  content       the new content of a page template
   * @param  storedContent the content it replaces
   * @return               the content to store
   */
  public String keepData(String content, String storedContent) {
    if (!StringUtils.contains(storedContent, EXTENSION_DATA)
        || StringUtils.isBlank(content)
        || toMap(content).containsKey(EXTENSION_DATA)) {
      return content;
    }
    return setData(content, toMap(storedContent).get(EXTENSION_DATA));
  }

  private String setData(String content, Object data) {
    if (data == null || StringUtils.isBlank(content)) {
      return content;
    }
    Map<String, Object> layout = toMap(content);
    layout.put(EXTENSION_DATA, data);
    return JsonUtils.toJsonString(layout);
  }

  @SuppressWarnings("unchecked")
  private Map<String, Object> toMap(String content) {
    Map<String, Object> layout = JsonUtils.fromJsonString(content, LinkedHashMap.class);
    return layout == null ? new LinkedHashMap<>() : layout;
  }

  private Collection<PageExtensionDataPlugin> getPlugins() {
    return applicationContext.getBeansOfType(PageExtensionDataPlugin.class).values();
  }

}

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

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationContext;

import org.exoplatform.portal.mop.page.PageKey;

import io.meeds.layout.model.LayoutModel;
import io.meeds.layout.plugin.PageExtensionDataPlugin;
import io.meeds.layout.util.JsonUtils;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PageExtensionDataServiceTest {

  private static final PageKey     PAGE_KEY = PageKey.parse("portal::test::home");

  private static final String      USER     = "john";

  @Mock
  private ApplicationContext       applicationContext;

  @Mock
  private PageExtensionDataPlugin  filesPlugin;

  @Mock
  private PageExtensionDataPlugin  otherPlugin;

  private PageExtensionDataService service;

  @BeforeEach
  void setUp() {
    Map<String, PageExtensionDataPlugin> plugins = new LinkedHashMap<>();
    plugins.put("other", otherPlugin);
    plugins.put("files", filesPlugin);
    when(applicationContext.getBeansOfType(PageExtensionDataPlugin.class)).thenReturn(plugins);
    when(filesPlugin.getName()).thenReturn("files");
    when(otherPlugin.getName()).thenReturn("other");
    service = new PageExtensionDataService();
    service.setApplicationContext(applicationContext);
  }

  @Test
  void exportsTheDataOfThePluginsThatHoldSome() {
    assertNull(service.exportData(PAGE_KEY));
    when(filesPlugin.exportData(PAGE_KEY)).thenReturn("data");
    when(otherPlugin.exportData(PAGE_KEY)).thenReturn(" ");
    assertEquals(Map.of("files", "data"), service.exportData(PAGE_KEY));
  }

  @Test
  void importsToEachPluginItsOwnData() {
    service.importData(PAGE_KEY, null, USER);
    service.importData(PAGE_KEY, Map.of("files", "data", "unknown", "x"), USER);
    verify(filesPlugin).importData(PAGE_KEY, "data", USER);
    // Without data, a plugin leaves the page without any
    verify(filesPlugin).importData(PAGE_KEY, null, USER);
    verify(otherPlugin, times(2)).importData(PAGE_KEY, null, USER);
    service.importData(PAGE_KEY, Map.of("files", " "), USER);
    verify(filesPlugin, times(2)).importData(PAGE_KEY, null, USER);
  }

  @Test
  void aFailingPluginLeavesTheOthersTheirImport() {
    doThrow(new IllegalStateException("failure")).when(otherPlugin).importData(any(), any(), any());
    assertDoesNotThrow(() -> service.importData(PAGE_KEY, Map.of("files", "data", "other", "x"), USER));
    verify(filesPlugin).importData(PAGE_KEY, "data", USER);
  }

  @Test
  void addsThePageDataToTheTemplateContent() {
    String content = "{\"title\":\"Home\",\"children\":[{\"id\":\"1\"}]}";
    assertEquals(content, service.addPageData(content, PAGE_KEY));

    when(filesPlugin.exportData(PAGE_KEY)).thenReturn("data");
    LayoutModel layout = JsonUtils.fromJsonString(service.addPageData(content, PAGE_KEY), LayoutModel.class);
    assertEquals("Home", layout.getTitle());
    assertEquals(1, layout.getChildren().size());
    assertEquals(Map.of("files", "data"), layout.getExtensionData());
  }

  @Test
  void keepsTheStoredDataUnlessTheNewContentBringsItsOwn() {
    String stored = "{\"title\":\"Old\",\"extensionData\":{\"files\":\"data\"}}";
    LayoutModel kept = JsonUtils.fromJsonString(service.keepData("{\"title\":\"New\"}", stored), LayoutModel.class);
    assertEquals("New", kept.getTitle());
    assertEquals(Map.of("files", "data"), kept.getExtensionData());

    String own = "{\"extensionData\":{\"files\":\"own\"}}";
    assertEquals(own, service.keepData(own, stored));
    assertEquals("{}", service.keepData("{}", "{}"));
    assertNull(service.keepData(null, stored));
  }

}

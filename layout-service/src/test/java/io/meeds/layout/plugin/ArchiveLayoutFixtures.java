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
package io.meeds.layout.plugin;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.apache.commons.lang3.StringUtils;
import org.mockito.stubbing.Answer;

import org.exoplatform.portal.config.model.Application;
import org.exoplatform.portal.config.model.Container;
import org.exoplatform.portal.config.model.ModelObject;
import org.exoplatform.portal.config.model.TransientApplicationState;
import org.exoplatform.portal.pom.spi.portlet.Portlet;

import io.meeds.layout.model.LayoutModel;
import io.meeds.layout.model.PortletInstancePreference;
import io.meeds.layout.util.JsonUtils;
import io.meeds.layout.util.LayoutStorageValidator;

/**
 * Layout content as an archive exported by another instance carries it: its
 * containers and windows name stored elements by storage id, which mean
 * nothing, or another stored window, on the instance importing it.
 */
final class ArchiveLayoutFixtures {

  static final String CONTAINER_TEMPLATE = "system:/groovy/portal/webui/container/UIContainer.gtmpl";

  /**
   * A window with a storage id and its own content and preferences, a window
   * with a storage id only, and a window with its content only
   */
  static final String WINDOWS            = """
      [{"storageId":"500","contentId":"app/ImportedPortlet","preferences":[{"name":"own","value":"archive value"}]},
       {"storageId":"501"},
       {"contentId":"app/OtherPortlet"}]""";

  private ArchiveLayoutFixtures() {
    // Test fixtures
  }

  /**
   * @return a container with a storage id, holding the windows
   */
  static String section() {
    return "{\"template\":\"" + CONTAINER_TEMPLATE + "\",\"storageId\":\"700\",\"children\":" + WINDOWS + "}";
  }

  /**
   * @return a site layout with a storage id and a default mobile order, holding
   *         a section
   */
  static String siteLayout() {
    return "{\"template\":\"" + CONTAINER_TEMPLATE + "\",\"storageId\":\"800\",\"mobileOrder\":\"REVERSED\",\"children\":[" + section() + "]}";
  }

  /**
   * @param  ownerType the type of the site the page belongs to
   * @param  ownerId   the name of the site the page belongs to
   * @param  name      the page name
   * @return           a page with a storage id, holding a section
   */
  static String page(String ownerType, String ownerId, String name) {
    return "{\"name\":\"" + name + "\",\"ownerType\":\"" + ownerType + "\",\"ownerId\":\"" + ownerId
        + "\",\"storageId\":\"900\",\"children\":[" + section() + "]}";
  }

  /**
   * @return the preferences of a window stored on the importing instance
   */
  static Portlet storedPreferences() {
    Portlet portlet = new Portlet();
    portlet.setValue("secret", "stored value");
    return portlet;
  }

  /**
   * Asserts that an imported layout names no stored element: no container or
   * window keeps a storage id, the window that had a storage id only is
   * dropped, and the two others are created from their own content and
   * preferences.
   *
   * @param imported the layout handed to the storage
   */
  static void assertNoStoredElement(ModelObject imported) {
    assertNoStorageId(imported);
    List<Application> windows = new ArrayList<>();
    collectWindows(imported, windows);
    assertEquals(2, windows.size());
    TransientApplicationState first = assertInstanceOf(TransientApplicationState.class, windows.get(0).getState());
    assertEquals("app/ImportedPortlet", first.getContentId());
    assertEquals("archive value", first.getContentState().getValue("own"));
    assertNull(first.getContentState().getValue("secret"));
    TransientApplicationState second = assertInstanceOf(TransientApplicationState.class, windows.get(1).getState());
    assertEquals("app/OtherPortlet", second.getContentId());
  }

  /**
   * Asserts that what an import hands to a layout publication is never
   * refused for an id: the publication refuses an id the edited layout does
   * not hold, and this layout carries none.
   *
   * @param imported the layout handed to the publication
   */
  static void assertAcceptedByPublication(Container imported) {
    assertDoesNotThrow(() -> LayoutStorageValidator.validateHeldStorageIds(Collections.emptyList(),
                                                                           imported.getChildren(),
                                                                           "outdated"));
  }

  /**
   * The preference expansion an export runs on each window, as the portlet
   * instance service does it: a window whose storage id is a number gets the
   * preferences of the stored window that id names, any other window keeps
   * its own.
   *
   * @return the answer of the expansion
   */
  static Answer<Void> expandPreferencesFromStorage() {
    return invocation -> {
      Application application = invocation.getArgument(0);
      if (StringUtils.isNumeric(application.getStorageId())) {
        application.setState(new TransientApplicationState("stored/Portlet", storedPreferences()));
      }
      return null;
    };
  }

  /**
   * @return the content of a template whose containers and windows carry
   *         storage ids: a container with an id holding the windows
   */
  static String templateContent() {
    return "{\"template\":\"" + CONTAINER_TEMPLATE + "\",\"children\":[" + section() + "]}";
  }

  /**
   * Asserts that a template export reads no stored window: the two windows
   * that have content keep their own preferences, none has one of a stored
   * window, and none keeps a storage id.
   *
   * @param exportedLayout the layout file of the export
   */
  static void assertExportedWithoutStoredPreferences(LayoutModel exportedLayout) {
    assertNoStorageId(exportedLayout);
    List<LayoutModel> windows = new ArrayList<>();
    collectWindows(exportedLayout, windows);
    assertEquals(2, windows.size());
    assertEquals("app/ImportedPortlet", windows.get(0).getContentId());
    assertEquals(List.of(new PortletInstancePreference("own", "archive value")), windows.get(0).getPreferences());
    assertEquals("app/OtherPortlet", windows.get(1).getContentId());
    assertTrue(windows.stream()
                      .map(LayoutModel::getPreferences)
                      .filter(Objects::nonNull)
                      .flatMap(List::stream)
                      .noneMatch(preference -> StringUtils.equals(preference.getName(), "secret")));
  }

  /**
   * Asserts that the content a template import stores names no stored
   * element: no container or window keeps a storage id, whatever the archive
   * carried.
   *
   * @param storedContent the content handed to the template storage
   */
  static void assertStoredWithoutStorageId(String storedContent) {
    assertNoStorageId(JsonUtils.fromJsonString(storedContent, LayoutModel.class));
  }

  /**
   * @param  export      what an export wrote
   * @param  entrySuffix the end of the name of the entry to read
   * @return             the layout that entry holds
   * @throws IOException when the export cannot be read
   */
  static LayoutModel readLayout(byte[] export, String entrySuffix) throws IOException {
    try (ZipInputStream zipInputStream = new ZipInputStream(new ByteArrayInputStream(export))) {
      ZipEntry entry;
      while ((entry = zipInputStream.getNextEntry()) != null) {
        if (entry.getName().endsWith(entrySuffix)) {
          return JsonUtils.fromJsonString(new String(zipInputStream.readAllBytes(), StandardCharsets.UTF_8), LayoutModel.class);
        }
      }
    }
    throw new IllegalStateException("No entry " + entrySuffix);
  }

  private static void assertNoStorageId(LayoutModel layout) {
    assertNull(layout.getStorageId());
    if (layout.getChildren() != null) {
      layout.getChildren().forEach(ArchiveLayoutFixtures::assertNoStorageId);
    }
  }

  private static void collectWindows(LayoutModel layout, List<LayoutModel> windows) {
    if (layout.getContentId() != null) {
      windows.add(layout);
    } else if (layout.getChildren() != null) {
      layout.getChildren().forEach(child -> collectWindows(child, windows));
    }
  }

  private static void assertNoStorageId(ModelObject element) {
    assertNull(element.getStorageId());
    if (element instanceof Container container && container.getChildren() != null) {
      container.getChildren().forEach(ArchiveLayoutFixtures::assertNoStorageId);
    }
  }

  private static void collectWindows(ModelObject element, List<Application> windows) {
    if (element instanceof Application application) {
      windows.add(application);
    } else if (element instanceof Container container && container.getChildren() != null) {
      container.getChildren().forEach(child -> collectWindows(child, windows));
    }
  }

}

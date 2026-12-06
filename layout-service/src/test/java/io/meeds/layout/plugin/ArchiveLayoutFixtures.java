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

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.exoplatform.portal.config.model.Application;
import org.exoplatform.portal.config.model.Container;
import org.exoplatform.portal.config.model.ModelObject;
import org.exoplatform.portal.config.model.TransientApplicationState;
import org.exoplatform.portal.pom.spi.portlet.Portlet;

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
   * @return a site layout with a storage id, holding a section
   */
  static String siteLayout() {
    return "{\"template\":\"" + CONTAINER_TEMPLATE + "\",\"storageId\":\"800\",\"children\":[" + section() + "]}";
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

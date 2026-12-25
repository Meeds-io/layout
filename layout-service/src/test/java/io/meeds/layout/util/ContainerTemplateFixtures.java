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
package io.meeds.layout.util;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.exoplatform.portal.config.model.Container;
import org.exoplatform.portal.config.model.ModelObject;

/**
 * Containers with a template, for the tests of the layout saves
 */
public final class ContainerTemplateFixtures {

  public static final String SITE_LAYOUT    = "system:/groovy/portal/webui/container/UISiteLayout.gtmpl";

  public static final String PAGE_LAYOUT    = "system:/groovy/portal/webui/container/UIPageLayout.gtmpl";

  public static final String CONTAINER      = "system:/groovy/portal/webui/container/UIContainer.gtmpl";

  public static final String OTHER_TEMPLATE = "war:/groovy/other/Other.gtmpl";

  public static final String STORED         = "app:/groovy/stored/Stored.gtmpl";

  private ContainerTemplateFixtures() {
    // Static utility
  }

  public static Container templated(String storageId, String template, ModelObject... children) {
    Container container = new Container(storageId);
    container.setTemplate(template);
    container.setChildren(new ArrayList<>(Arrays.asList(children)));
    return container;
  }

  /**
   * @return the templates of the containers of the given elements, each one
   *         before those of its children
   */
  public static List<String> templates(List<ModelObject> elements) {
    List<String> templates = new ArrayList<>();
    collectTemplates(elements, templates);
    return templates;
  }

  private static void collectTemplates(List<ModelObject> elements, List<String> templates) {
    for (ModelObject element : elements) {
      if (element instanceof Container container) {
        templates.add(container.getTemplate());
        collectTemplates(container.getChildren(), templates);
      }
    }
  }

}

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

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import org.apache.commons.lang3.StringUtils;

import org.exoplatform.commons.utils.Safe;
import org.exoplatform.portal.config.model.Container;
import org.exoplatform.portal.config.model.ModelObject;

/**
 * Sets the template each container of a layout is saved with.
 */
public final class ContainerTemplateUtils {

  private static final Set<String> TEMPLATE_ADDRESSES = Set.of(EntityMapper.SITE_LAYOUT_TEMPLATE,
                                                               EntityMapper.PAGE_LAYOUT_TEMPLATE,
                                                               EntityMapper.CONTAINER_TEMPLATE);

  private ContainerTemplateUtils() {
    // Static utility
  }

  /**
   * Sets, on each container to save, at any depth, the template it is saved
   * with. A container the stored layouts hold under its storage id keeps the
   * stored template. Any other container is a new one: a blank template, a name
   * made of letters only and the addresses of the site layout, page layout and
   * container templates are kept, and any other value is replaced by the
   * address of the container template.
   *
   * @param storedElements the root elements of the stored layouts, null
   *          elements ignored
   * @param savedElements the root elements of the layout to save, whose
   *          containers are modified, null elements ignored
   */
  public static void setSavedTemplates(Collection<? extends ModelObject> storedElements,
                                       Collection<? extends ModelObject> savedElements) {
    if (savedElements == null) {
      return;
    }
    Map<Long, String> storedTemplates = new HashMap<>();
    if (storedElements != null) {
      storedElements.forEach(element -> collectTemplates(element, storedTemplates));
    }
    savedElements.forEach(element -> setTemplates(element, storedTemplates));
  }

  /**
   * Sets the templates of the layout of a site as {@link #setSavedTemplates}
   * does, except for its root sent with the site layout template, which keeps
   * it.
   *
   * @param storedElements the root elements of the stored layouts, null
   *          elements ignored
   * @param siteLayout the root container of the layout to save, whose
   *          containers are modified
   */
  public static void setSavedSiteTemplates(Collection<? extends ModelObject> storedElements, Container siteLayout) {
    if (siteLayout != null && EntityMapper.SITE_LAYOUT_TEMPLATE.equals(siteLayout.getTemplate())) {
      setSavedTemplates(storedElements, siteLayout.getChildren());
    } else {
      setSavedTemplates(storedElements, Collections.singletonList(siteLayout));
    }
  }

  private static void collectTemplates(ModelObject element, Map<Long, String> storedTemplates) {
    if (element instanceof Container container) {
      // Same parsing as the storage, which updates the element when it is positive
      long containerId = Safe.parseLong(container.getStorageId());
      if (containerId > 0) {
        storedTemplates.put(containerId, container.getTemplate());
      }
      if (container.getChildren() != null) {
        container.getChildren().forEach(child -> collectTemplates(child, storedTemplates));
      }
    }
  }

  private static void setTemplates(ModelObject element, Map<Long, String> storedTemplates) {
    if (element instanceof Container container) {
      long containerId = Safe.parseLong(container.getStorageId());
      if (storedTemplates.containsKey(containerId)) {
        container.setTemplate(storedTemplates.get(containerId));
      } else if (!isKept(container.getTemplate())) {
        container.setTemplate(EntityMapper.CONTAINER_TEMPLATE);
      }
      if (container.getChildren() != null) {
        container.getChildren().forEach(child -> setTemplates(child, storedTemplates));
      }
    }
  }

  private static boolean isKept(String template) {
    return StringUtils.isBlank(template)
           || TEMPLATE_ADDRESSES.contains(template)
           || StringUtils.isAlpha(template);
  }

}

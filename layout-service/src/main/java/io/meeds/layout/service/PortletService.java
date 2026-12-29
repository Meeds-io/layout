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
package io.meeds.layout.service;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

import org.apache.commons.collections4.CollectionUtils;

import org.springframework.stereotype.Service;

import org.exoplatform.portal.config.model.Application;
import org.exoplatform.portal.config.model.Container;
import org.exoplatform.portal.config.model.ModelObject;
import org.exoplatform.portal.config.model.TransientApplicationState;
import org.exoplatform.portal.pom.spi.portlet.Portlet;
import org.exoplatform.portal.pom.spi.portlet.Preference;
import org.exoplatform.services.log.ExoLogger;
import org.exoplatform.services.log.Log;

import io.meeds.layout.model.LayoutModel;
import io.meeds.layout.model.PortletDescriptor;
import io.meeds.layout.model.PortletInstancePreference;
import io.meeds.layout.model.SectionTemplate;
import io.meeds.layout.storage.PortletInstanceStorage;
import io.meeds.layout.storage.PortletStorage;
import io.meeds.layout.storage.SectionTemplateStorage;
import io.meeds.layout.util.JsonUtils;
import io.meeds.layout.util.PortletUtils;

@Service
public class PortletService {

  private static final Log       LOG = ExoLogger.getLogger(PortletService.class);

  private PortletStorage         portletStorage;

  private SectionTemplateStorage sectionTemplateStorage;

  private PortletInstanceStorage portletInstanceStorage;

  private LayoutAclService       layoutAclService;

  public PortletService(PortletStorage portletStorage,
                        SectionTemplateStorage sectionTemplateStorage,
                        PortletInstanceStorage portletInstanceStorage,
                        LayoutAclService layoutAclService) {
    this.portletStorage = portletStorage;
    this.sectionTemplateStorage = sectionTemplateStorage;
    this.portletInstanceStorage = portletInstanceStorage;
    this.layoutAclService = layoutAclService;
  }

  /**
   * @return a {@link List} of {@link PortletDescriptor}
   */
  public List<PortletDescriptor> getPortlets() {
    return portletStorage.getPortletDescriptors();
  }

  /**
   * @param id
   * @return {@link PortletDescriptor} corresponding to contentId or portletName
   */
  public PortletDescriptor getPortlet(String id) {
    return portletStorage.getPortletDescriptor(id);
  }

  /**
   * The portlet is found by its name, the segment of the id after its last
   * "/", whatever application part or leading slash the id carries, the key
   * the portal renders a window by.
   *
   * @param id a portlet's contentId or name
   * @return the preference names only the portlet itself writes, empty when
   *         it declares none or is unknown
   */
  public Set<String> getProtectedPreferences(String id) {
    return getDeclaredPreferences(id, PortletDescriptor::getProtectedPreferences);
  }

  /**
   * The portlet is found as for {@link #getProtectedPreferences(String)}.
   *
   * @param id a portlet's contentId or name
   * @return the preference names only an administrator writes, empty when the
   *         portlet declares none or is unknown
   */
  public Set<String> getAdministratorPreferences(String id) {
    return getDeclaredPreferences(id, PortletDescriptor::getAdministratorPreferences);
  }

  /**
   * @param id a portlet's contentId or name
   * @param username the user writing preferences
   * @return the preference names only an administrator writes that the user may
   *         not change: none for an administrator
   */
  public Set<String> getReservedPreferences(String id, String username) {
    Set<String> names = getAdministratorPreferences(id);
    return names.isEmpty() || layoutAclService.isAdministrator(username) ? Collections.emptySet() : names;
  }

  /**
   * Removes the protected preferences from every window of a client-built
   * layout that carries its own preferences, a window to create, a copy of a
   * stored window without its storage id included: the window then gets none of
   * them. A window sent by storage id keeps its stored preferences, whatever
   * the client sends.
   *
   * @param children the layout's children, walked recursively
   */
  public void stripProtectedPreferences(Collection<ModelObject> children) {
    getWindowsToCreate(children).forEach(window -> {
      Set<String> names = getProtectedPreferences(window.getContentId());
      if (!names.isEmpty()) {
        removePreferences(window, preference -> names.contains(preference.getName()));
      }
    });
  }

  /**
   * On every window to create of a client-built layout, a copy of a stored
   * window without its storage id included, keeps a value of a preference only
   * an administrator writes when a section template or a portlet instance holds
   * the same name and value for the same portlet, and removes it otherwise. The
   * window's other preferences and a null value stay, as does every value an
   * administrator sends. A window sent by storage id keeps its stored
   * preferences, whatever the client sends. The section templates and portlet
   * instances are read once, and only when such a value is present.
   *
   * @param children the layout's children, walked recursively
   * @param username the user saving the layout
   */
  public void stripUnknownAdministratorPreferences(Collection<ModelObject> children, String username) {
    List<TransientApplicationState> windows = getWindowsToCreate(children).filter(this::hasAdministratorValue).toList();
    if (windows.isEmpty() || layoutAclService.isAdministrator(username)) {
      return;
    }
    Map<String, Set<PortletInstancePreference>> storedValues = getStoredValues();
    windows.forEach(window -> {
      Set<String> names = getAdministratorPreferences(window.getContentId());
      Set<PortletInstancePreference> portletValues =
                                                   storedValues.getOrDefault(PortletUtils.getPortletName(window.getContentId()),
                                                                             Collections.emptySet());
      removePreferences(window,
                        preference -> names.contains(preference.getName())
                                      && preference.getValue() != null
                                      && !portletValues.contains(new PortletInstancePreference(preference.getName(),
                                                                                              preference.getValue())));
    });
  }

  private Set<String> getDeclaredPreferences(String id, Function<PortletDescriptor, List<String>> declaration) {
    String portletName = PortletUtils.getPortletName(id);
    PortletDescriptor portlet = portletName == null ? null : getPortlet(portletName);
    List<String> names = portlet == null ? null : declaration.apply(portlet);
    return CollectionUtils.isEmpty(names) ? Collections.emptySet() : Set.copyOf(names);
  }

  private Stream<TransientApplicationState> getWindowsToCreate(Collection<ModelObject> children) {
    if (CollectionUtils.isEmpty(children)) {
      return Stream.empty();
    }
    return children.stream().flatMap(child -> {
      if (child instanceof Container container) {
        return getWindowsToCreate(container.getChildren());
      } else if (child instanceof Application application
                 && application.getState() instanceof TransientApplicationState state
                 && state.getContentState() instanceof Portlet) {
        return Stream.of(state);
      }
      return Stream.empty();
    });
  }

  private boolean hasAdministratorValue(TransientApplicationState window) {
    Set<String> names = getAdministratorPreferences(window.getContentId());
    return !names.isEmpty()
           && StreamSupport.stream(((Portlet) window.getContentState()).spliterator(), false)
                           .anyMatch(preference -> names.contains(preference.getName()) && preference.getValue() != null);
  }

  private void removePreferences(TransientApplicationState window, Predicate<Preference> removed) {
    Map<String, Preference> kept = new LinkedHashMap<>();
    for (Preference preference : (Portlet) window.getContentState()) {
      if (!removed.test(preference)) {
        kept.put(preference.getName(), preference);
      }
    }
    window.setContentState(new Portlet(kept));
  }

  /**
   * @return by portlet name, the preferences that the section templates and the
   *         portlet instances hold
   */
  private Map<String, Set<PortletInstancePreference>> getStoredValues() {
    Map<String, Set<PortletInstancePreference>> values = new HashMap<>();
    sectionTemplateStorage.getSectionTemplates().forEach(template -> addStoredValues(values, readContent(template)));
    portletInstanceStorage.getPortletInstances()
                          .forEach(instance -> addStoredValues(values, instance.getContentId(), instance.getPreferences()));
    return values;
  }

  private void addStoredValues(Map<String, Set<PortletInstancePreference>> values, LayoutModel element) {
    if (element != null) {
      addStoredValues(values, element.getContentId(), element.getPreferences());
      CollectionUtils.emptyIfNull(element.getChildren()).forEach(child -> addStoredValues(values, child));
    }
  }

  private void addStoredValues(Map<String, Set<PortletInstancePreference>> values,
                               String contentId,
                               List<PortletInstancePreference> preferences) {
    String portletName = PortletUtils.getPortletName(contentId);
    if (portletName != null && CollectionUtils.isNotEmpty(preferences)) {
      values.computeIfAbsent(portletName, name -> new HashSet<>()).addAll(preferences);
    }
  }

  private LayoutModel readContent(SectionTemplate sectionTemplate) {
    try {
      return JsonUtils.fromJsonString(sectionTemplate.getContent(), LayoutModel.class);
    } catch (Exception e) {
      LOG.warn("The content of section template {} can't be read, its preference values are ignored",
               sectionTemplate.getId(),
               e);
      return null;
    }
  }

}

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

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.collections4.MapUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.math.NumberUtils;
import org.springframework.stereotype.Service;

import org.exoplatform.commons.exception.ObjectNotFoundException;
import org.exoplatform.portal.config.UserACL;
import org.exoplatform.portal.config.model.Application;
import org.exoplatform.portal.config.model.TransientApplicationState;
import org.exoplatform.portal.mop.service.LayoutService;
import org.exoplatform.portal.pom.spi.portlet.Portlet;
import org.exoplatform.portal.pom.spi.portlet.Preference;
import org.exoplatform.services.listener.ListenerService;
import org.exoplatform.services.log.ExoLogger;
import org.exoplatform.services.log.Log;
import org.exoplatform.services.resources.LocaleConfigService;
import org.exoplatform.social.attachment.AttachmentService;

import io.meeds.layout.model.PortletDescriptor;
import io.meeds.layout.model.PortletInstance;
import io.meeds.layout.model.PortletInstanceCategory;
import io.meeds.layout.model.PortletInstanceContext;
import io.meeds.layout.model.PortletInstancePreference;
import io.meeds.layout.plugin.PortletInstancePreferencePlugin;
import io.meeds.layout.plugin.attachment.PortletInstanceAttachmentPlugin;
import io.meeds.layout.plugin.translation.PortletInstanceCategoryTranslationPlugin;
import io.meeds.layout.plugin.translation.PortletInstanceTranslationPlugin;
import io.meeds.layout.storage.PortletInstanceCategoryStorage;
import io.meeds.layout.storage.PortletInstanceLayoutStorage;
import io.meeds.layout.storage.PortletInstanceStorage;
import io.meeds.social.translation.model.TranslationField;
import io.meeds.social.translation.service.TranslationService;

import jakarta.annotation.PostConstruct;

@Service
public class PortletInstanceService {

  public static final String                           INSTANCE_CREATED_EVENT    = "layout.portletInstance.created";

  public static final String                           INSTANCE_UPDATED_EVENT    = "layout.portletInstance.updated";

  public static final String                           INSTANCE_DELETED_EVENT    = "layout.portletInstance.deleted";

  public static final String                           CATEGORY_CREATED_EVENT    = "layout.portletInstanceCategory.created";

  public static final String                           CATEGORY_UPDATED_EVENT    = "layout.portletInstanceCategory.updated";

  public static final String                           CATEGORY_DELETED_EVENT    = "layout.portletInstanceCategory.deleted";

  private static final List<String>                    EVERYONE_PERMISSIONS_LIST = Collections.singletonList(UserACL.EVERYONE);

  private static final Log                             LOG                       =
                                                           ExoLogger.getLogger(PortletInstanceService.class);

  private LayoutAclService                             layoutAclService;

  private LayoutService                                layoutService;

  private TranslationService                           translationService;

  private AttachmentService                            attachmentService;

  private LocaleConfigService                          localeConfigService;

  private PortletInstanceCategoryStorage               portletInstanceCategoryStorage;

  private PortletInstanceStorage                       portletInstanceStorage;

  private PortletInstanceLayoutStorage                 portletInstanceLayoutStorage;

  private PortletService                               portletService;

  private ListenerService                              listenerService;

  private Map<String, PortletInstancePreferencePlugin> preferencePlugins;

  // The plugins collected as beans, by bean name: read at the first lookup of
  // a window's preferences, never at start, since asking a plugin another
  // add-on's context contributes for its portlet name creates that bean
  private Supplier<Map<String, PortletInstancePreferencePlugin>> collectedPreferencePlugins;

  // The bean names of the collected plugins already read
  private Set<String>                                  readCollectedPreferencePlugins;

  private volatile boolean                             collectedPreferencePluginsRead;

  public PortletInstanceService(LayoutAclService layoutAclService,
                                LayoutService layoutService,
                                TranslationService translationService,
                                AttachmentService attachmentService,
                                LocaleConfigService localeConfigService,
                                PortletInstanceCategoryStorage portletInstanceCategoryStorage,
                                PortletInstanceStorage portletInstanceStorage,
                                PortletInstanceLayoutStorage portletInstanceLayoutStorage,
                                PortletService portletService,
                                ListenerService listenerService) {
    this.layoutAclService = layoutAclService;
    this.layoutService = layoutService;
    this.translationService = translationService;
    this.attachmentService = attachmentService;
    this.localeConfigService = localeConfigService;
    this.portletInstanceCategoryStorage = portletInstanceCategoryStorage;
    this.portletInstanceStorage = portletInstanceStorage;
    this.portletInstanceLayoutStorage = portletInstanceLayoutStorage;
    this.portletService = portletService;
    this.listenerService = listenerService;
  }

  @PostConstruct
  public void init() {
    this.preferencePlugins = new ConcurrentHashMap<>();
    this.readCollectedPreferencePlugins = ConcurrentHashMap.newKeySet();
  }

  /**
   * Names the plugins collected as beans. None is read here: each is asked its
   * portlet name at the first lookup of a window's preferences, in its own
   * guard, so that a plugin that cannot be created fails neither the start nor
   * the other plugins.
   *
   * @param collectedPreferencePlugins gives the collected plugins by bean name
   */
  public void setCollectedPreferencePlugins(Supplier<Map<String, PortletInstancePreferencePlugin>> collectedPreferencePlugins) {
    this.collectedPreferencePlugins = collectedPreferencePlugins;
    this.readCollectedPreferencePlugins.clear();
    this.collectedPreferencePluginsRead = false;
  }

  public void addPortletInstancePreferencePlugin(PortletInstancePreferencePlugin plugin) {
    preferencePlugins.put(plugin.getPortletName(), plugin);
  }

  public void removePortletInstancePreferencePlugin(String portletName) {
    preferencePlugins.remove(portletName);
  }

  public List<PortletInstance> getPortletInstances(long categoryId, String username, Locale locale, boolean expand) {
    return getPortletInstances(categoryId, false, username, locale, expand);
  }

  /**
   * @param  categoryId     the category of the instances, all of them when
   *                          less than 1
   * @param  newsletterOnly when true, only the instances offered in
   *                          newsletters
   * @param  username       the user whose permissions filter the instances
   * @param  locale         the language of the computed labels
   * @param  expand         whether to compute the labels and illustration
   * @return                the instances the user may add to a page
   */
  public List<PortletInstance> getPortletInstances(long categoryId,
                                                   boolean newsletterOnly,
                                                   String username,
                                                   Locale locale,
                                                   boolean expand) {
    List<PortletInstance> portletInstances = categoryId < 1 ? portletInstanceStorage.getPortletInstances() :
                                                            portletInstanceStorage.getPortletInstances(categoryId);
    portletInstances = portletInstances.stream()
                                       .filter(p -> !newsletterOnly || Boolean.TRUE.equals(p.getNewsletter()))
                                       .filter(p -> this.hasPermission(p, username))
                                       .toList();
    if (expand) {
      portletInstances.stream().forEach(portletInstance -> computePortletInstanceAttributes(locale, portletInstance));
    }
    return portletInstances;
  }

  public List<PortletInstanceCategory> getPortletInstanceCategories() {
    return portletInstanceCategoryStorage.getPortletInstanceCategories();
  }

  public List<PortletInstanceCategory> getPortletInstanceCategories(String username, Locale locale, boolean expand) {
    return getPortletInstanceCategories(false, username, locale, expand);
  }

  /**
   * @param  newsletterOnly when true, only the categories holding an instance
   *                          offered in newsletters that the user may add to a
   *                          page: a category with no such instance is left
   *                          out
   * @param  username       the user whose permissions filter the categories
   * @param  locale         the language of the computed labels
   * @param  expand         whether to compute the labels
   * @return                the categories the user may pick an instance from
   */
  public List<PortletInstanceCategory> getPortletInstanceCategories(boolean newsletterOnly,
                                                                    String username,
                                                                    Locale locale,
                                                                    boolean expand) {
    List<PortletInstanceCategory> portletInstanceCategories = portletInstanceCategoryStorage.getPortletInstanceCategories();
    portletInstanceCategories = portletInstanceCategories.stream().filter(c -> this.hasPermission(c, username)).toList();
    if (newsletterOnly) {
      Set<Long> categoryIds = getPortletInstances(0, true, username, locale, false).stream()
                                                                                  .map(PortletInstance::getCategoryId)
                                                                                  .collect(Collectors.toSet());
      portletInstanceCategories = portletInstanceCategories.stream().filter(c -> categoryIds.contains(c.getId())).toList();
    }
    if (expand && locale != null) {
      portletInstanceCategories.stream().forEach(c -> computePortletInstanceCategoryAttributes(locale, c));
    }
    return portletInstanceCategories;
  }

  public PortletInstance getPortletInstance(long id,
                                            String username,
                                            Locale locale,
                                            boolean expand) throws IllegalAccessException, ObjectNotFoundException {
    PortletInstance portletInstance = portletInstanceStorage.getPortletInstance(id);
    if (portletInstance == null) {
      throw new ObjectNotFoundException("Portlet instance not found");
    }
    if (!this.hasPermission(portletInstance, username)) {
      throw new IllegalAccessException();
    }
    if (expand && locale != null) {
      computePortletInstanceAttributes(locale, portletInstance);
    }
    return portletInstance;
  }

  public PortletInstanceCategory getPortletInstanceCategory(long id) {
    return portletInstanceCategoryStorage.getPortletInstanceCategory(id);
  }

  public PortletInstanceCategory getPortletInstanceCategory(long id,
                                                            String username,
                                                            Locale locale,
                                                            boolean expand) throws ObjectNotFoundException,
                                                                            IllegalAccessException {
    PortletInstanceCategory portletInstanceCategory = portletInstanceCategoryStorage.getPortletInstanceCategory(id);
    if (portletInstanceCategory == null) {
      throw new ObjectNotFoundException("Portlet instance category not found");
    }
    if (!this.hasPermission(portletInstanceCategory, username)) {
      throw new IllegalAccessException();
    }
    if (expand) {
      computePortletInstanceCategoryAttributes(locale, portletInstanceCategory);
    }
    return portletInstanceCategory;
  }

  public PortletInstance getPortletInstance(long id) {
    return portletInstanceStorage.getPortletInstance(id);
  }

  public PortletInstance createPortletInstance(PortletInstance portletInstance, String username) throws IllegalAccessException {
    if (!layoutAclService.isAdministrator(username)) {
      throw new IllegalAccessException("User isn't authorized to create a Portlet instance");
    }
    PortletInstance createdPortletInstance = portletInstanceStorage.createPortletInstance(portletInstance);
    listenerService.broadcast(INSTANCE_CREATED_EVENT, username, createdPortletInstance);
    return createdPortletInstance;
  }

  public PortletInstance createPortletInstance(PortletInstance portletInstance) {
    PortletInstance createdPortletInstance = portletInstanceStorage.createPortletInstance(portletInstance);
    listenerService.broadcast(INSTANCE_CREATED_EVENT, null, createdPortletInstance);
    return createdPortletInstance;
  }

  public PortletInstanceCategory createPortletInstanceCategory(PortletInstanceCategory portletInstanceCategory,
                                                               String username) throws IllegalAccessException {
    if (!layoutAclService.isAdministrator(username)) {
      throw new IllegalAccessException("User isn't authorized to create a Portlet instance Category");
    }
    PortletInstanceCategory createdPortletInstanceCategory =
                                                           portletInstanceCategoryStorage.createPortletInstanceCategory(portletInstanceCategory);
    listenerService.broadcast(CATEGORY_CREATED_EVENT, username, createdPortletInstanceCategory);
    return createdPortletInstanceCategory;
  }

  public PortletInstanceCategory createPortletInstanceCategory(PortletInstanceCategory category) {
    PortletInstanceCategory createdPortletInstanceCategory =
                                                           portletInstanceCategoryStorage.createPortletInstanceCategory(category);
    listenerService.broadcast(CATEGORY_CREATED_EVENT, null, createdPortletInstanceCategory);
    return createdPortletInstanceCategory;
  }

  public void deletePortletInstance(long id, String username) throws IllegalAccessException, ObjectNotFoundException {
    if (!layoutAclService.isAdministrator(username)) {
      throw new IllegalAccessException("User isn't authorized to delete a Portlet instance");
    }
    PortletInstance portletInstance = getPortletInstance(id);
    if (portletInstance == null) {
      throw new ObjectNotFoundException("Portlet instance doesn't exist");
    }
    if (portletInstance.isSystem()) {
      throw new IllegalAccessException("Can't delete a system Portlet instance");
    }
    deletePortletInstanceFromStore(id);
    listenerService.broadcast(INSTANCE_DELETED_EVENT, username, portletInstance);
  }

  public void deletePortletInstance(long id) throws ObjectNotFoundException {
    PortletInstance portletInstance = getPortletInstance(id);
    if (portletInstance == null) {
      throw new ObjectNotFoundException("Portlet instance doesn't exist");
    }
    deletePortletInstanceFromStore(id);
    listenerService.broadcast(INSTANCE_DELETED_EVENT, null, portletInstance);
  }

  public void deletePortletInstanceCategory(long id, String username) throws IllegalAccessException, ObjectNotFoundException {
    if (!layoutAclService.isAdministrator(username)) {
      throw new IllegalAccessException("User isn't authorized to create a Portlet instance Category");
    }
    PortletInstanceCategory portletInstanceCategory = getPortletInstanceCategory(id);
    if (portletInstanceCategory == null) {
      throw new ObjectNotFoundException("Portlet instance Category doesn't exist");
    }
    if (portletInstanceCategory.isSystem()) {
      throw new IllegalAccessException("Can't delete a system Portlet instance Category");
    }
    deletePortletInstanceCategoryFromStore(id);
    listenerService.broadcast(CATEGORY_DELETED_EVENT, username, portletInstanceCategory);
  }

  public void deletePortletInstanceCategory(long id) throws ObjectNotFoundException {
    PortletInstanceCategory portletInstanceCategory = getPortletInstanceCategory(id);
    if (portletInstanceCategory == null) {
      throw new ObjectNotFoundException("Portlet instance Category doesn't exist");
    }
    deletePortletInstanceCategoryFromStore(id);
    listenerService.broadcast(CATEGORY_DELETED_EVENT, null, portletInstanceCategory);
  }

  public PortletInstance updatePortletInstance(PortletInstance portletInstance, String username) throws ObjectNotFoundException,
                                                                                                 IllegalAccessException {
    if (!layoutAclService.isAdministrator(username)) {
      throw new IllegalAccessException("User isn't authorized to update a Portlet instance");
    }
    resolveNewsletter(portletInstance);
    PortletInstance updatedPortletInstance = portletInstanceStorage.updatePortletInstance(portletInstance);
    listenerService.broadcast(INSTANCE_UPDATED_EVENT, username, updatedPortletInstance);
    return updatedPortletInstance;
  }

  public PortletInstance updatePortletInstance(PortletInstance portletInstance) throws ObjectNotFoundException {
    resolveNewsletter(portletInstance);
    PortletInstance updatedPortletInstance = portletInstanceStorage.updatePortletInstance(portletInstance);
    listenerService.broadcast(INSTANCE_UPDATED_EVENT, null, updatedPortletInstance);
    return updatedPortletInstance;
  }

  public PortletInstanceCategory updatePortletInstanceCategory(PortletInstanceCategory portletInstanceCategory,
                                                               String username) throws ObjectNotFoundException,
                                                                                IllegalAccessException {
    if (!layoutAclService.isAdministrator(username)) {
      throw new IllegalAccessException("User isn't authorized to update a Portlet instance category");
    }
    PortletInstanceCategory updatedPortletInstanceCategory =
                                                           portletInstanceCategoryStorage.updatePortletInstanceCategory(portletInstanceCategory);
    listenerService.broadcast(CATEGORY_UPDATED_EVENT, username, updatedPortletInstanceCategory);
    return updatedPortletInstanceCategory;
  }

  public PortletInstanceCategory updatePortletInstanceCategory(PortletInstanceCategory portletInstanceCategory) throws ObjectNotFoundException {
    PortletInstanceCategory updatedPortletInstanceCategory =
                                                           portletInstanceCategoryStorage.updatePortletInstanceCategory(portletInstanceCategory);
    listenerService.broadcast(CATEGORY_UPDATED_EVENT, null, updatedPortletInstanceCategory);
    return updatedPortletInstanceCategory;
  }

  /**
   * Retrieves the window to display for a request, named by its portlet
   * instance id or by its storage id. A window owned by a portlet instance is
   * returned with the current permissions of that portlet instance as access
   * permissions, whatever its stored copy holds: a permission change of the
   * portlet instance applies to its display at once, for the groups it adds as
   * for those it removes. The returned model is read for this call and the
   * stored window isn't written. The access permissions of any other window
   * are its own.
   *
   * @param  portletInstanceId       the portlet instance id, or 0 when not
   *                                   requested
   * @param  applicationStorageId    the window storage id, or 0 when not
   *                                   requested
   * @param  username                the user requesting the window
   * @return                         the window, or null when none is requested
   * @throws IllegalAccessException  when the permissions of the window, or of
   *                                   its portlet instance, don't admit the
   *                                   user
   * @throws ObjectNotFoundException when the portlet instance or the window
   *                                   doesn't exist
   */
  public Application getPortletInstanceApplication(long portletInstanceId,
                                                   long applicationStorageId,
                                                   String username) throws IllegalAccessException, ObjectNotFoundException {
    PortletInstance portletInstance =
                                    portletInstanceId <= 0 ? null : getPortletInstance(portletInstanceId, username, null, false);
    Application application = portletInstanceLayoutStorage.getPortletInstanceApplication(portletInstance,
                                                                                         applicationStorageId);
    if (portletInstance == null && applicationStorageId > 0) {
      if (application == null) {
        throw new ObjectNotFoundException(String.format("Application with id %s wasn't found", applicationStorageId));
      }
      portletInstance = getApplicationPortletInstance(applicationStorageId, username);
      if (portletInstance == null && !layoutAclService.hasAccessPermission(application, username)) {
        throw new IllegalAccessException(String.format("Application with id %s isn't accessible", applicationStorageId));
      }
    }
    if (application != null && portletInstance != null) {
      application.setAccessPermissions(toAccessPermissions(portletInstance));
    }
    return application;
  }

  public List<PortletInstancePreference> getPortletInstancePreferences(long portletInstanceId,
                                                                       PortletInstanceContext portletInstanceContext,
                                                                       String username) throws IllegalAccessException,
                                                                                        ObjectNotFoundException {
    PortletInstance portletInstance = getPortletInstance(portletInstanceId, username, null, false);
    return getPortletInstancePreferences(portletInstance, portletInstanceContext);
  }

  public List<PortletInstancePreference> getApplicationPreferences(long applicationId,
                                                                   String username,
                                                                   PortletInstanceContext portletInstanceContext) throws IllegalAccessException,
                                                                                                                  ObjectNotFoundException {
    Application application = portletInstanceLayoutStorage.getApplication(applicationId);
    if (application == null) {
      throw new ObjectNotFoundException(String.format("Application with id %s wasn't found", applicationId));
    }
    PortletInstance portletInstance = getApplicationPortletInstance(applicationId, username);
    if (portletInstance == null
        && !layoutAclService.isAdministrator(username)
        && Arrays.stream(application.getAccessPermissions())
                 .noneMatch(permission -> layoutAclService.hasPermission(username, permission))) {
      throw new IllegalAccessException(String.format("Application with id %s access denied", applicationId));
    }
    return getApplicationPreferences(application, portletInstanceContext);
  }

  /**
   * Reads a window for a user, resolving the portlet instance that owns it
   * once. A window owned by a portlet instance is admitted by the current
   * permissions of that portlet instance, whatever its stored copy holds, and
   * by none when that portlet instance no longer exists: it is returned with
   * those permissions as access permissions. Any other window is admitted by
   * its own access permissions and returned as it is. The model is the
   * caller's own, read for its request: the stored window isn't written.
   *
   * @param  application the window model
   * @param  username    the user requesting the window
   * @return             the window when the user is admitted, else null
   */
  public Application getAccessibleApplication(Application application, String username) {
    long portletInstanceId = getPortletInstanceId(application);
    if (portletInstanceId <= 0) {
      return layoutAclService.hasAccessPermission(application, username) ? application : null;
    }
    PortletInstance portletInstance = portletInstanceStorage.getPortletInstance(portletInstanceId);
    if (portletInstance == null || !hasPermission(portletInstance, username)) {
      return null;
    }
    application.setAccessPermissions(toAccessPermissions(portletInstance));
    return application;
  }

  public long getApplicationPortletInstanceId(long applicationId) {
    return portletInstanceLayoutStorage.getApplicationPortletInstanceId(applicationId);
  }

  public long getPortletInstanceApplicationId(long portletInstanceId) {
    return portletInstanceLayoutStorage.getPortletInstanceApplicationId(portletInstanceId);
  }

  public List<PortletInstance> getPortletInstances() {
    return portletInstanceStorage.getPortletInstances();
  }

  public void exportApplicationPreferences(Application application) {
    exportApplicationPreferences(application, false);
  }

  /**
   * @param application the window whose preferences become its own state
   * @param copy whether the window is copied on a page, so that it keeps its
   *          protected preferences ({@link PortletInstanceContext#COPY_PROPERTY})
   */
  public void exportApplicationPreferences(Application application, boolean copy) {
    Portlet preferences = copy ? toPortlet(getApplicationPreferences(application,
                                                                     new PortletInstanceContext(false,
                                                                                                Map.of(PortletInstanceContext.COPY_PROPERTY,
                                                                                                       "true"))))
                               : getApplicationPortletPreferences(application);
    String portletContentId = layoutService.getId(application.getState());
    application.setState(new TransientApplicationState(portletContentId, preferences));
  }

  public Portlet getApplicationPortletPreferences(Application application) {
    return getApplicationPortletPreferences(application, new PortletInstanceContext(false, null));
  }

  /**
   * @param application the window
   * @param portletInstanceContext the context the preferences are generated
   *          for, passed to the portlet's preference plugin
   * @return the window's preferences as its plugin generates them for that
   *         context
   */
  public Portlet getApplicationPortletPreferences(Application application, PortletInstanceContext portletInstanceContext) {
    List<PortletInstancePreference> exportedPreferences = getApplicationPreferences(application, portletInstanceContext);
    Map<String, Preference> preferencesMap = exportedPreferences.stream()
                                                                .collect(Collectors.toMap(PortletInstancePreference::getName,
                                                                                          p -> new Preference(p.getName(),
                                                                                                              p.getValue(),
                                                                                                              false)));
    return new Portlet(preferencesMap);
  }

  public void expandPortletPreferences(Application application, PortletInstanceContext portletInstanceContext) {
    String portletContentId = layoutService.getId(application.getState());
    List<PortletInstancePreference> preferences = getApplicationPreferences(application, portletInstanceContext);
    Map<String, Preference> preferencesMap = preferences.stream()
                                                        .collect(Collectors.toMap(PortletInstancePreference::getName,
                                                                                  p -> new Preference(p.getName(),
                                                                                                      p.getValue(),
                                                                                                      false)));
    TransientApplicationState applicationState = new TransientApplicationState(portletContentId, new Portlet(preferencesMap));
    application.setState(applicationState);
  }

  /**
   * An update that does not state whether the instance is offered in
   * newsletters keeps the stored value: a caller that builds the instance from
   * scratch does not reset it.
   */
  private void resolveNewsletter(PortletInstance portletInstance) {
    if (portletInstance.getNewsletter() == null) {
      PortletInstance storedPortletInstance = portletInstanceStorage.getPortletInstance(portletInstance.getId());
      portletInstance.setNewsletter(storedPortletInstance != null && Boolean.TRUE.equals(storedPortletInstance.getNewsletter()));
    }
  }

  /**
   * Retrieves the portlet instance owning a window, refusing a user whom its
   * permissions don't admit, as
   * {@link #getPortletInstance(long, String, Locale, boolean)} does when the
   * portlet instance is named by its id. The permissions of the portlet
   * instance are the ones that apply to the window it owns, not the copy
   * stored on the window.
   *
   * @param  applicationStorageId    the window storage id
   * @param  username                the user requesting the window
   * @return                         the portlet instance owning the window, or
   *                                 null when the window is owned by none
   * @throws IllegalAccessException  when the permissions of the portlet
   *                                   instance don't admit the user
   * @throws ObjectNotFoundException when the portlet instance no longer
   *                                   exists
   */
  private PortletInstance getApplicationPortletInstance(long applicationStorageId,
                                                        String username) throws IllegalAccessException, ObjectNotFoundException {
    long portletInstanceId = getApplicationPortletInstanceId(applicationStorageId);
    return portletInstanceId > 0 ? getPortletInstance(portletInstanceId, username, null, false) : null;
  }

  private long getPortletInstanceId(Application application) {
    long applicationStorageId = NumberUtils.toLong(application.getStorageId(), 0);
    return applicationStorageId > 0 ? getApplicationPortletInstanceId(applicationStorageId) : 0;
  }

  private String[] toAccessPermissions(PortletInstance portletInstance) {
    List<String> permissions = portletInstance.getPermissions();
    return (CollectionUtils.isEmpty(permissions) ? EVERYONE_PERMISSIONS_LIST : permissions).toArray(new String[0]);
  }

  private void deletePortletInstanceFromStore(long id) throws ObjectNotFoundException {
    try {
      attachmentService.deleteAttachments(PortletInstanceAttachmentPlugin.OBJECT_TYPE, String.valueOf(id));
    } catch (Exception e) {
      LOG.debug("Error while deleting attachments of deleted Portlet instance", e);
    }
    try {
      translationService.deleteTranslationLabels(PortletInstanceTranslationPlugin.OBJECT_TYPE, id);
    } catch (Exception e) {
      LOG.debug("Error while deleting translation labels of deleted Portlet instance", e);
    }
    portletInstanceStorage.deletePortletInstance(id);
  }

  private void deletePortletInstanceCategoryFromStore(long id) throws ObjectNotFoundException {
    try {
      translationService.deleteTranslationLabels(PortletInstanceCategoryTranslationPlugin.OBJECT_TYPE, id);
    } catch (ObjectNotFoundException e) {
      LOG.debug("Error while deleting translation labels of deleted Portlet instance Category", e);
    }
    portletInstanceCategoryStorage.deletePortletInstanceCategory(id);
  }

  private void computePortletInstanceAttributes(Locale locale, PortletInstance portletInstance) {
    portletInstance.setName(getLabel(PortletInstanceTranslationPlugin.OBJECT_TYPE,
                                     portletInstance.getId(),
                                     PortletInstanceTranslationPlugin.TITLE_FIELD_NAME,
                                     locale));
    portletInstance.setDescription(getLabel(PortletInstanceTranslationPlugin.OBJECT_TYPE,
                                            portletInstance.getId(),
                                            PortletInstanceTranslationPlugin.DESCRIPTION_FIELD_NAME,
                                            locale));
    List<String> attachmentFileIds = attachmentService.getAttachmentFileIds(PortletInstanceAttachmentPlugin.OBJECT_TYPE,
                                                                            String.valueOf(portletInstance.getId()));
    if (CollectionUtils.isNotEmpty(attachmentFileIds)) {
      portletInstance.setIllustrationId(Long.parseLong(attachmentFileIds.get(0)));
    }
    portletInstance.setApplicationId(getPortletInstanceApplicationId(portletInstance.getId()));
    PortletDescriptor portlet = portletService.getPortlet(portletInstance.getContentId());
    if (portlet != null) {
      portletInstance.setEditable(portlet.isEditable());
    }
  }

  private void computePortletInstanceCategoryAttributes(Locale locale, PortletInstanceCategory portletInstanceCategory) {
    portletInstanceCategory.setName(getLabel(PortletInstanceCategoryTranslationPlugin.OBJECT_TYPE,
                                             portletInstanceCategory.getId(),
                                             PortletInstanceCategoryTranslationPlugin.TITLE_FIELD_NAME,
                                             locale));
  }

  private List<PortletInstancePreference> getPortletInstancePreferences(PortletInstance portletInstance,
                                                                        PortletInstanceContext portletInstanceContext) throws ObjectNotFoundException {
    Application application = portletInstanceLayoutStorage.getOrCreatePortletInstanceApplication(portletInstance);
    if (application == null) {
      throw new ObjectNotFoundException(String.format("Portlet Instance with id %s wasn't found", portletInstance.getId()));
    }
    return getApplicationPreferences(application, portletInstanceContext);
  }

  private List<PortletInstancePreference> getApplicationPreferences(Application application,
                                                                    PortletInstanceContext portletInstanceContext) {
    String portletName = portletInstanceLayoutStorage.getApplicationPortletName(application);
    Portlet preferences;
    if (StringUtils.isNumeric(application.getStorageId())) {
      preferences = portletInstanceLayoutStorage.getApplicationPreferences(Long.parseLong(application.getStorageId()));
    } else if (application.getState() instanceof TransientApplicationState transientState) {
      // Can happen when application is coming from AddonContainer
      preferences = transientState.getContentState();
    } else {
      preferences = null;
    }
    readCollectedPreferencePlugins();
    PortletInstancePreferencePlugin plugin = portletName == null ? null : preferencePlugins.get(portletName);
    List<PortletInstancePreference> applicationPreferences;
    if (plugin == null && preferences == null) {
      return Collections.emptyList();
    } else if (plugin != null) {
      applicationPreferences = plugin.generatePreferences(application, preferences, portletInstanceContext);
    } else {
      applicationPreferences = StreamSupport.stream(preferences.spliterator(), false)
                                            .map(p -> new PortletInstancePreference(p.getName(), p.getValue()))
                                            .toList();
    }
    // the protected preferences reach no reader nor template, but a draft of
    // the same window, published back over it, or its copy on a page
    if (isDraft(portletInstanceContext) || CollectionUtils.isEmpty(applicationPreferences)) {
      return applicationPreferences;
    }
    Set<String> protectedPreferences = portletService.getProtectedPreferences(portletName);
    return protectedPreferences.isEmpty() ? applicationPreferences
                                          : applicationPreferences.stream()
                                                                  .filter(preference -> !protectedPreferences.contains(preference.getName()))
                                                                  .toList();
  }

  /**
   * @return whether the preferences are generated for the window itself: its
   *         draft, published back over it, or its copy on a page
   */
  private static boolean isDraft(PortletInstanceContext portletInstanceContext) {
    return portletInstanceContext != null
           && portletInstanceContext.getProperties() != null
           && (StringUtils.equals(portletInstanceContext.getProperties().get(PortletInstanceContext.DRAFT_PROPERTY), "true")
               || StringUtils.equals(portletInstanceContext.getProperties().get(PortletInstanceContext.COPY_PROPERTY), "true"));
  }

  private static Portlet toPortlet(List<PortletInstancePreference> preferences) {
    return new Portlet(preferences.stream()
                                  .collect(Collectors.toMap(PortletInstancePreference::getName,
                                                            p -> new Preference(p.getName(), p.getValue(), false))));
  }

  /**
   * Reads the collected plugins not read yet. A plugin that cannot be created
   * is read again at the next lookup: until then its portlet's windows are
   * exported as those of a portlet with no plugin. A plugin an add-on
   * registered itself under the same portlet name is kept.
   */
  private void readCollectedPreferencePlugins() {
    if (collectedPreferencePluginsRead || collectedPreferencePlugins == null) {
      return;
    }
    Map<String, PortletInstancePreferencePlugin> collectedPlugins;
    try {
      collectedPlugins = collectedPreferencePlugins.get();
    } catch (RuntimeException e) {
      LOG.error("The collected portlet preference plugins can't be listed, they are read again at the next lookup", e);
      return;
    }
    boolean allRead = true;
    for (Map.Entry<String, PortletInstancePreferencePlugin> collectedPlugin : collectedPlugins.entrySet()) {
      if (readCollectedPreferencePlugins.contains(collectedPlugin.getKey())) {
        continue;
      }
      try {
        preferencePlugins.putIfAbsent(collectedPlugin.getValue().getPortletName(), collectedPlugin.getValue());
        readCollectedPreferencePlugins.add(collectedPlugin.getKey());
      } catch (RuntimeException e) {
        allRead = false;
        LOG.error("The portlet preference plugin '{}' can't be read: its portlet's windows are exported with every preference until it is, at a next lookup",
                  collectedPlugin.getKey(),
                  e);
      }
    }
    collectedPreferencePluginsRead = allRead;
  }

  private String getLabel(String objectType, long objectId, String fieldName, Locale locale) {
    if (locale == null) {
      locale = localeConfigService.getDefaultLocaleConfig().getLocale();
    }
    try {
      TranslationField translationField = translationService.getTranslationField(objectType, objectId, fieldName);
      if (translationField != null && MapUtils.isNotEmpty(translationField.getLabels())) {
        String label = translationField.getLabels().get(locale);
        if (label == null) {
          Locale defaultLocale = localeConfigService.getDefaultLocaleConfig().getLocale();
          label = translationField.getLabels().get(defaultLocale);
        }
        if (label == null) {
          label = translationField.getLabels().values().iterator().next();
        }
        return label;
      } else {
        return null;
      }
    } catch (ObjectNotFoundException e) {
      return null;
    }
  }

  private boolean hasPermission(PortletInstance portletInstance, String username) {
    List<String> permissions = portletInstance.getPermissions();
    return CollectionUtils.isEmpty(permissions) || permissions.equals(EVERYONE_PERMISSIONS_LIST)
           || (StringUtils.isNotBlank(username)
               && permissions.stream().anyMatch(p -> layoutAclService.hasPermission(username, p)));
  }

  private boolean hasPermission(PortletInstanceCategory category, String username) {
    List<String> permissions = category.getPermissions();
    return CollectionUtils.isEmpty(permissions) || permissions.equals(EVERYONE_PERMISSIONS_LIST)
           || (StringUtils.isNotBlank(username)
               && permissions.stream().anyMatch(p -> layoutAclService.hasPermission(username, p)));
  }

}

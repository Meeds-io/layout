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
package io.meeds.layout.plugin.upgrade;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.apache.commons.collections.CollectionUtils;
import org.apache.commons.lang3.StringUtils;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import org.exoplatform.commons.api.settings.SettingService;
import org.exoplatform.commons.persistence.impl.EntityManagerService;
import org.exoplatform.commons.upgrade.UpgradeProductPlugin;
import org.exoplatform.commons.utils.ListAccess;
import org.exoplatform.container.xml.InitParams;
import org.exoplatform.portal.config.model.Application;
import org.exoplatform.portal.config.model.Container;
import org.exoplatform.portal.config.model.ModelObject;
import org.exoplatform.portal.config.model.Page;
import org.exoplatform.portal.config.model.PortalConfig;
import org.exoplatform.portal.jdbc.entity.PageEntity;
import org.exoplatform.portal.jdbc.entity.SiteEntity;
import org.exoplatform.portal.jdbc.entity.WindowEntity;
import org.exoplatform.portal.mop.SiteKey;
import org.exoplatform.portal.mop.SiteType;
import org.exoplatform.portal.mop.dao.PageDAO;
import org.exoplatform.portal.mop.dao.SiteDAO;
import org.exoplatform.portal.mop.dao.WindowDAO;
import org.exoplatform.portal.mop.page.PageKey;
import org.exoplatform.portal.mop.service.LayoutService;
import org.exoplatform.portal.mop.storage.LayoutStorage;
import org.exoplatform.portal.mop.storage.cache.CacheLayoutStorage;
import org.exoplatform.services.cache.CacheService;
import org.exoplatform.services.log.ExoLogger;
import org.exoplatform.services.log.Log;

import io.meeds.common.ContainerTransactional;
import io.meeds.layout.model.ApplicationReferenceUpgrade;
import io.meeds.layout.model.PortletInstance;
import io.meeds.layout.service.PortletInstanceService;

import jakarta.persistence.EntityManager;
import lombok.SneakyThrows;

/**
 * Moves the stored windows and the Layout catalog instance of a portlet to a
 * new content id, or removes them. A removal takes each window out of the
 * page or site layout that holds it, saving that layout whole through
 * {@link LayoutService}, so that no layout keeps the id of a deleted window,
 * and deletes the permissions of the window. A window that no page or site
 * layout holds is deleted with its permissions, once every layout could be
 * read; a window a layout body holds and its model does not is kept. A window
 * held by no layout is read again just before its deletion, and deleted only
 * if it still exists with the removed content id. What remains is a layout written,
 * between its read and that deletion, to hold a window it did not hold: it
 * would keep the id of the deleted window.
 */
public class LayoutApplicationReferenceUpgradePlugin extends UpgradeProductPlugin {

  private static final String               ENABLED_PARAM = "enabled";

  private static final String               ID_PROP       = "id";

  private static final String               TYPE_PROP     = "type";

  private static final String               CHILDREN_PROP = "children";

  private static final String               WINDOW_TYPE   = "WINDOW";

  private static final Log                  LOG           = ExoLogger.getLogger(LayoutApplicationReferenceUpgradePlugin.class);

  private CacheService                      cacheService;

  private PortletInstanceService            portletInstanceService;

  private WindowDAO                         windowDAO;

  private LayoutService                     layoutService;

  private LayoutStorage                     layoutStorage;

  private PageDAO                           pageDAO;

  private SiteDAO                           siteDAO;

  private EntityManagerService              entityManagerService;

  private List<ApplicationReferenceUpgrade> upgrades;

  private boolean                           enabled;

  public LayoutApplicationReferenceUpgradePlugin(CacheService cacheService,
                                                 SettingService settingService,
                                                 PortletInstanceService portletInstanceService,
                                                 WindowDAO windowDAO,
                                                 LayoutService layoutService,
                                                 LayoutStorage layoutStorage,
                                                 PageDAO pageDAO,
                                                 SiteDAO siteDAO,
                                                 EntityManagerService entityManagerService,
                                                 InitParams initParams) {
    super(settingService, initParams);
    this.portletInstanceService = portletInstanceService;
    this.windowDAO = windowDAO;
    this.layoutService = layoutService;
    this.layoutStorage = layoutStorage;
    this.pageDAO = pageDAO;
    this.siteDAO = siteDAO;
    this.entityManagerService = entityManagerService;
    this.cacheService = cacheService;
    this.upgrades = initParams.getObjectParamValues(ApplicationReferenceUpgrade.class);
    this.enabled = !initParams.containsKey(ENABLED_PARAM)
                   || Boolean.parseBoolean(initParams.getValueParam(ENABLED_PARAM).getValue());
  }

  @Override
  public void processUpgrade(String oldVersion, String newVersion) {
    long start = System.currentTimeMillis();
    LOG.info("Start:: Upgrade Application ContentId {}", getName());
    try {
      upgradeApplications();
      LOG.info("End:: Upgrade Application ContentId {} in {} ms", getName(), System.currentTimeMillis() - start);
    } finally {
      this.cacheService.getCacheInstance(CacheLayoutStorage.PORTLET_PREFERENCES_CACHE_NAME).clearCache();
    }
  }

  @Override
  public boolean shouldProceedToUpgrade(String newVersion, String previousVersion) {
    return enabled && CollectionUtils.isNotEmpty(upgrades);
  }

  @SneakyThrows
  @ContainerTransactional
  public void upgradeApplications() { // NOSONAR
    List<PortletInstance> portletInstances = portletInstanceService.getPortletInstances();

    // The windows of every removal are taken out of the layouts in one scan
    Map<String, List<Long>> removedWindowIds = new HashMap<>();
    for (ApplicationReferenceUpgrade applicationModification : upgrades) {
      if (applicationModification.isRemoval() && applicationModification.isUpgradePages()) {
        removedWindowIds.put(applicationModification.getOldContentId(),
                             windowDAO.findIdsByContentIds(List.of(applicationModification.getOldContentId()), 0, 0));
      }
    }
    Set<Long> removed = new HashSet<>();
    Set<Long> failed = new HashSet<>();
    removeWindows(removedWindowIds, removed, failed);

    for (ApplicationReferenceUpgrade applicationModification : upgrades) {
      String oldContentId = applicationModification.getOldContentId();
      String newContentId = applicationModification.getNewContentId();
      int modifiedLines = 0;
      if (applicationModification.isModification()) {
        if (applicationModification.isUpgradePages()) {
          modifiedLines = windowDAO.updateContentId(oldContentId, newContentId);
        }
        if (applicationModification.isUpgradePortletInstance()) {
          PortletInstance portletInstance = portletInstances.stream()
                                                            .filter(p -> StringUtils.equals(oldContentId, p.getContentId()))
                                                            .findFirst()
                                                            .orElse(null);
          if (portletInstance != null) {
            portletInstance.setContentId(newContentId);
            portletInstanceService.updatePortletInstance(portletInstance);
          }
        }
      } else if (applicationModification.isRemoval()) {
        if (applicationModification.isUpgradePages()) {
          modifiedLines = (int) removedWindowIds.get(oldContentId).stream().filter(removed::contains).count();
        }
        if (applicationModification.isUpgradePortletInstance()) {
          PortletInstance portletInstance = portletInstances.stream()
                                                            .filter(p -> StringUtils.equals(oldContentId, p.getContentId()))
                                                            .findFirst()
                                                            .orElse(null);
          if (portletInstance != null) {
            portletInstanceService.deletePortletInstance(portletInstance.getId());
          }
        }
      }

      if (modifiedLines > 0) {
        LOG.info("| -- UPDATE::Application Reference: {} items migrated from '{}' to '{}' successfully",
                 modifiedLines,
                 oldContentId,
                 newContentId);
      }
    }
    if (!failed.isEmpty()) {
      // Thrown once every entry is processed, so that the upgrade is not
      // recorded as done and runs again at the next startup; the windows
      // already removed are not found then
      throw new IllegalStateException("Windows " + failed + " not removed from their layout");
    }
  }

  /**
   * Removes the given windows from the layouts that hold them, with their
   * permissions.
   *
   * @param windowIdsByContentId the windows to remove, by content id
   * @param removed receives the windows removed
   * @param failed receives the windows of a layout that could not be saved
   */
  void removeWindows(Map<String, List<Long>> windowIdsByContentId, Set<Long> removed, Set<Long> failed) {
    Set<Long> remaining = new HashSet<>();
    windowIdsByContentId.values().forEach(remaining::addAll);
    if (remaining.isEmpty()) {
      return;
    }
    Set<String> unreadLayouts = new HashSet<>();
    removeFromPages(remaining, removed, failed, unreadLayouts);
    removeFromSites(remaining, removed, failed, unreadLayouts);
    if (unreadLayouts.isEmpty()) {
      for (Long windowId : remaining) {
        // Held by no page or site layout when read: read again at its turn
        try {
          WindowEntity window = windowDAO.find(windowId);
          if (window != null && windowIdsByContentId.containsKey(window.getContentId())) {
            deleteWindow(windowId);
            removed.add(windowId);
          }
        } catch (RuntimeException e) {
          LOG.warn("| -- Window {} held by no layout not deleted", windowId, e);
          failed.add(windowId);
        }
      }
    } else if (!remaining.isEmpty()) {
      // One of the unread layouts may hold them: deleting them would leave
      // their ids in it
      LOG.warn("| -- Windows {} found in no readable layout are kept, layouts {} could not be read",
               remaining,
               unreadLayouts);
    }
  }

  @SneakyThrows
  private void removeFromPages(Set<Long> remaining, Set<Long> removed, Set<Long> failed, Set<String> unreadLayouts) {
    ListAccess<PageKey> pageKeys = pageDAO.findByQuery(null, null, null, 0, 0);
    for (PageKey pageKey : pageKeys.load(0, -1)) {
      if (remaining.isEmpty()) {
        return;
      }
      PageEntity pageEntity = pageDAO.findByKey(pageKey);
      Set<Long> windowIds = pageEntity == null ? Set.of() : getWindowIds(pageEntity.getPageBody(), remaining);
      detach(pageEntity);
      if (windowIds == null) {
        unreadLayouts.add(pageKey.format());
      } else if (!windowIds.isEmpty()) {
        try {
          Page page = layoutService.getPage(pageKey);
          Set<Long> removedIds = page == null ? Set.of() : removeApplications(page, windowIds);
          if (!removedIds.isEmpty()) {
            layoutService.save(page);
            removedIds.forEach(this::deleteWindowPermissions);
            removed.addAll(removedIds);
            LOG.info("| -- Page {}: {} windows removed", pageKey.format(), removedIds.size());
          }
          keepWindowsNotRemoved(pageKey.format(), windowIds, removedIds);
          remaining.removeAll(windowIds);
        } catch (RuntimeException e) {
          LOG.warn("| -- Page {}: windows {} not removed", pageKey.format(), windowIds, e);
          remaining.removeAll(windowIds);
          failed.addAll(windowIds);
        }
      }
    }
  }

  private void removeFromSites(Set<Long> remaining, Set<Long> removed, Set<Long> failed, Set<String> unreadLayouts) {
    for (SiteType siteType : SiteType.values()) {
      for (SiteKey siteKey : siteDAO.findSiteKey(siteType)) {
        if (remaining.isEmpty()) {
          return;
        }
        SiteEntity siteEntity = siteDAO.findByKey(siteKey);
        Set<Long> windowIds = siteEntity == null ? Set.of() : getWindowIds(siteEntity.getSiteBody(), remaining);
        detach(siteEntity);
        if (windowIds == null) {
          unreadLayouts.add(siteKey.toString());
        } else if (!windowIds.isEmpty()) {
          try {
            PortalConfig site = layoutService.getPortalConfig(siteKey);
            Container siteLayout = site == null ? null : site.getPortalLayout();
            Set<Long> removedIds = siteLayout == null ? Set.of() : removeApplications(siteLayout, windowIds);
            if (!removedIds.isEmpty()) {
              layoutService.save(site);
              removedIds.forEach(this::deleteWindowPermissions);
              removed.addAll(removedIds);
              LOG.info("| -- Site {}: {} windows removed", siteKey, removedIds.size());
            }
            keepWindowsNotRemoved(siteKey.toString(), windowIds, removedIds);
            remaining.removeAll(windowIds);
          } catch (RuntimeException e) {
            LOG.warn("| -- Site {}: windows {} not removed", siteKey, windowIds, e);
            remaining.removeAll(windowIds);
            failed.addAll(windowIds);
          }
        }
      }
    }
  }

  private Set<Long> removeApplications(Container container, Set<Long> windowIds) {
    Set<Long> removedIds = new HashSet<>();
    if (container.getChildren() != null) {
      Iterator<ModelObject> iterator = container.getChildren().iterator();
      while (iterator.hasNext()) {
        ModelObject child = iterator.next();
        if (child instanceof Application application) {
          Long windowId = parseId(application.getStorageId());
          if (windowId != null && windowIds.contains(windowId)) {
            iterator.remove();
            removedIds.add(windowId);
          }
        } else if (child instanceof Container childContainer) {
          removedIds.addAll(removeApplications(childContainer, windowIds));
        }
      }
    }
    return removedIds;
  }

  private void keepWindowsNotRemoved(String layout, Set<Long> windowIds, Set<Long> removedIds) {
    Set<Long> keptIds = new HashSet<>(windowIds);
    keptIds.removeAll(removedIds);
    if (!keptIds.isEmpty()) {
      // The layout body holds them but its model does not: deleting them
      // would leave their ids in that body
      LOG.warn("| -- Layout {}: windows {} not found in its model are kept", layout, keptIds);
    }
  }

  /**
   * @return the ids of the given windows that the body holds, or null when the
   *         body cannot be read
   */
  private Set<Long> getWindowIds(String body, Set<Long> windowIds) {
    Set<Long> result = new HashSet<>();
    if (StringUtils.isNotBlank(body)) {
      try {
        collectWindowIds(new JSONArray(body), windowIds, result);
      } catch (JSONException | ClassCastException e) {
        LOG.warn("| -- Layout body not readable, its windows are not checked: {}", body, e);
        return null; // NOSONAR
      }
    }
    return result;
  }

  private void collectWindowIds(JSONArray components, Set<Long> windowIds, Set<Long> result) {
    if (components == null) {
      return;
    }
    for (int i = 0; i < components.length(); i++) {
      JSONObject component = components.getJSONObject(i);
      if (WINDOW_TYPE.equals(component.optString(TYPE_PROP))) {
        Long windowId = parseId(component.optString(ID_PROP));
        if (windowId != null && windowIds.contains(windowId)) {
          result.add(windowId);
        }
      }
      collectWindowIds(component.optJSONArray(CHILDREN_PROP), windowIds, result);
    }
  }

  /**
   * Releases a layout entity read only for its body, so that a scan of every
   * layout does not keep them all in the persistence context
   */
  private void detach(Object entity) {
    if (entity != null && entityManagerService != null) {
      EntityManager entityManager = entityManagerService.getEntityManager();
      if (entityManager != null && entityManager.contains(entity)) {
        entityManager.detach(entity);
      }
    }
  }

  private void deleteWindow(Long windowId) {
    deleteWindowPermissions(windowId);
    windowDAO.deleteById(windowId);
  }

  private void deleteWindowPermissions(Long windowId) {
    layoutStorage.deletePermissions(WindowEntity.class.getName(), windowId);
  }

  private Long parseId(String id) {
    try {
      return StringUtils.isBlank(id) ? null : Long.valueOf(id.trim());
    } catch (NumberFormatException e) {
      return null;
    }
  }

}

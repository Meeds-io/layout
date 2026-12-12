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

import static org.mockito.Mockito.verify;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

import java.io.Serializable;
import java.util.Collections;
import java.util.List;

import org.mockito.ArgumentCaptor;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.exoplatform.commons.api.settings.SettingService;
import org.exoplatform.commons.persistence.impl.EntityManagerService;
import org.exoplatform.container.xml.InitParams;
import org.exoplatform.commons.utils.ListAccess;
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
import org.exoplatform.services.cache.ExoCache;

import io.meeds.layout.model.ApplicationReferenceUpgrade;
import io.meeds.layout.model.PortletInstance;
import io.meeds.layout.service.PortletInstanceService;

import jakarta.persistence.EntityManager;
import lombok.SneakyThrows;

@ExtendWith(MockitoExtension.class)
public class LayoutApplicationReferenceUpgradePluginTest {

  @Mock
  private CacheService                   cacheService;

  @Mock
  private SettingService                 settingService;

  @Mock
  private PortletInstanceService         portletInstanceService;

  @Mock
  private WindowDAO                      windowDAO;

  @Mock
  private LayoutService                  layoutService;

  @Mock
  private LayoutStorage                  layoutStorage;

  @Mock
  private PageDAO                        pageDAO;

  @Mock
  private SiteDAO                        siteDAO;

  @Mock
  private EntityManagerService           entityManagerService;

  @Mock
  private EntityManager                  entityManager;

  @Mock
  private InitParams                     initParams;

  @Mock
  private ApplicationReferenceUpgrade    applicationModification;

  @Mock
  private PortletInstance                portletInstance;

  @Mock
  private ExoCache<Serializable, Object> portletPreferencesCache;

  private String                         oldContentId = "oldApp/oldContentId";

  private String                         newContentId = "newApp/newContentId";

  @BeforeEach
  public void before() {
    when(cacheService.getCacheInstance(CacheLayoutStorage.PORTLET_PREFERENCES_CACHE_NAME)).thenReturn(portletPreferencesCache);
  }

  @Test
  @SneakyThrows
  public void processUpgradeWithModification() {
    when(initParams.getObjectParamValues(ApplicationReferenceUpgrade.class)).thenReturn(Collections.singletonList(applicationModification));
    when(portletInstanceService.getPortletInstances()).thenReturn(Collections.singletonList(portletInstance));
    when(portletInstance.getContentId()).thenReturn(oldContentId);
    when(applicationModification.isModification()).thenReturn(true);
    when(applicationModification.getOldContentId()).thenReturn(oldContentId);
    when(applicationModification.getNewContentId()).thenReturn(newContentId);
    when(applicationModification.isUpgradePages()).thenReturn(true);
    when(applicationModification.isUpgradePortletInstance()).thenReturn(true);

    LayoutApplicationReferenceUpgradePlugin applicationReferenceUpgradePlugin =
                                                                              new LayoutApplicationReferenceUpgradePlugin(cacheService,
                                                                                                                          settingService,
                                                                                                                          portletInstanceService,
                                                                                                                          windowDAO,
                                                                                                                          layoutService,
                                                                                                                          layoutStorage,
                                                                                                                          pageDAO,
                                                                                                                          siteDAO,
                                                                                                                          entityManagerService,
                                                                                                                          initParams);
    assertTrue(applicationReferenceUpgradePlugin.shouldProceedToUpgrade(null, null));

    applicationReferenceUpgradePlugin.processUpgrade(null, null);

    verify(windowDAO).updateContentId(oldContentId, newContentId);
    verify(portletInstanceService).updatePortletInstance(portletInstance);
    verify(portletPreferencesCache).clearCache();
  }

  @Test
  @SneakyThrows
  public void processUpgradeWithRemoval() {
    when(initParams.getObjectParamValues(ApplicationReferenceUpgrade.class)).thenReturn(Collections.singletonList(applicationModification));
    when(portletInstanceService.getPortletInstances()).thenReturn(Collections.singletonList(portletInstance));
    when(portletInstance.getContentId()).thenReturn(oldContentId);
    when(applicationModification.isRemoval()).thenReturn(true);
    when(applicationModification.getOldContentId()).thenReturn(oldContentId);
    when(applicationModification.getNewContentId()).thenReturn(newContentId);
    when(applicationModification.isUpgradePages()).thenReturn(true);
    when(applicationModification.isUpgradePortletInstance()).thenReturn(true);
    when(portletInstance.getId()).thenReturn(2l);

    LayoutApplicationReferenceUpgradePlugin applicationReferenceUpgradePlugin =
                                                                              new LayoutApplicationReferenceUpgradePlugin(cacheService,
                                                                                                                          settingService,
                                                                                                                          portletInstanceService,
                                                                                                                          windowDAO,
                                                                                                                          layoutService,
                                                                                                                          layoutStorage,
                                                                                                                          pageDAO,
                                                                                                                          siteDAO,
                                                                                                                          entityManagerService,
                                                                                                                          initParams);
    assertTrue(applicationReferenceUpgradePlugin.shouldProceedToUpgrade(null, null));

    applicationReferenceUpgradePlugin.processUpgrade(null, null);

    verify(windowDAO).findIdsByContentIds(List.of(oldContentId), 0, 0);
    verify(windowDAO, never()).deleteByContentId(anyString());
    verify(portletInstanceService).deletePortletInstance(2l);
    verify(portletPreferencesCache).clearCache();
  }

  @Test
  @SneakyThrows
  public void processUpgradeWithModificationIgnoreAll() {
    when(initParams.getObjectParamValues(ApplicationReferenceUpgrade.class)).thenReturn(Collections.singletonList(applicationModification));
    when(portletInstanceService.getPortletInstances()).thenReturn(Collections.singletonList(portletInstance));
    when(applicationModification.isModification()).thenReturn(true);
    when(applicationModification.getOldContentId()).thenReturn(oldContentId);
    when(applicationModification.getNewContentId()).thenReturn(newContentId);

    LayoutApplicationReferenceUpgradePlugin applicationReferenceUpgradePlugin =
                                                                              new LayoutApplicationReferenceUpgradePlugin(cacheService,
                                                                                                                          settingService,
                                                                                                                          portletInstanceService,
                                                                                                                          windowDAO,
                                                                                                                          layoutService,
                                                                                                                          layoutStorage,
                                                                                                                          pageDAO,
                                                                                                                          siteDAO,
                                                                                                                          entityManagerService,
                                                                                                                          initParams);
    assertTrue(applicationReferenceUpgradePlugin.shouldProceedToUpgrade(null, null));

    applicationReferenceUpgradePlugin.processUpgrade(null, null);

    verify(windowDAO, never()).updateContentId(oldContentId, newContentId);
    verify(portletInstanceService, never()).updatePortletInstance(portletInstance);
    verify(portletPreferencesCache).clearCache();
  }

  @Test
  @SneakyThrows
  public void processUpgradeWithRemovalIgnoreAll() {
    when(initParams.getObjectParamValues(ApplicationReferenceUpgrade.class)).thenReturn(Collections.singletonList(applicationModification));
    when(portletInstanceService.getPortletInstances()).thenReturn(Collections.singletonList(portletInstance));
    when(applicationModification.isRemoval()).thenReturn(true);
    when(applicationModification.getOldContentId()).thenReturn(oldContentId);
    when(applicationModification.getNewContentId()).thenReturn(newContentId);

    LayoutApplicationReferenceUpgradePlugin applicationReferenceUpgradePlugin =
                                                                              new LayoutApplicationReferenceUpgradePlugin(cacheService,
                                                                                                                          settingService,
                                                                                                                          portletInstanceService,
                                                                                                                          windowDAO,
                                                                                                                          layoutService,
                                                                                                                          layoutStorage,
                                                                                                                          pageDAO,
                                                                                                                          siteDAO,
                                                                                                                          entityManagerService,
                                                                                                                          initParams);
    assertTrue(applicationReferenceUpgradePlugin.shouldProceedToUpgrade(null, null));
    applicationReferenceUpgradePlugin.processUpgrade(null, null);

    verify(windowDAO, never()).deleteByContentId(oldContentId);
    verify(windowDAO, never()).findIdsByContentIds(anyList(), anyInt(), anyInt());
    verify(portletInstanceService, never()).deletePortletInstance(2l);
    verify(portletPreferencesCache).clearCache();
  }

  /**
   * A removed window leaves the layout that holds it, nested in a container of
   * a page or in a site layout, through a save of that layout, so that no
   * layout keeps its id; its permissions are deleted too, and a window no
   * layout holds is deleted with its permissions.
   */
  @Test
  @SneakyThrows
  public void processUpgradeWithRemovalCleansLayoutsAndPermissions() {
    when(initParams.getObjectParamValues(ApplicationReferenceUpgrade.class)).thenReturn(Collections.singletonList(applicationModification));
    when(portletInstanceService.getPortletInstances()).thenReturn(Collections.emptyList());
    when(applicationModification.isRemoval()).thenReturn(true);
    when(applicationModification.getOldContentId()).thenReturn(oldContentId);
    when(applicationModification.isUpgradePages()).thenReturn(true);
    when(windowDAO.findIdsByContentIds(List.of(oldContentId), 0, 0)).thenReturn(List.of(10L, 11L, 12L));
    when(windowDAO.find(12L)).thenReturn(window(oldContentId));

    PageKey pageWithWindow = PageKey.parse("portal::global::withWindow");
    PageKey pageWithoutWindow = PageKey.parse("portal::global::withoutWindow");
    when(pageDAO.findByQuery(null, null, null, 0, 0)).thenReturn(listAccess(pageWithWindow, pageWithoutWindow));
    when(pageDAO.findByKey(pageWithWindow)).thenReturn(pageEntity("""
        [{"id":5,"type":"CONTAINER","children":[{"id":10,"type":"WINDOW"},{"id":7,"type":"WINDOW"}]}]
        """));
    when(pageDAO.findByKey(pageWithoutWindow)).thenReturn(pageEntity("""
        [{"id":6,"type":"CONTAINER","children":[{"id":8,"type":"WINDOW"}]},{"id":12,"type":"CONTAINER"}]
        """));
    Page page = new Page();
    Container pageContainer = container(new Application("10"), new Application("7"));
    page.setChildren(new java.util.ArrayList<>(List.of(pageContainer)));
    when(layoutService.getPage(pageWithWindow)).thenReturn(page);

    SiteKey siteKey = SiteKey.portal("global");
    when(siteDAO.findSiteKey(SiteType.PORTAL)).thenReturn(List.of(siteKey));
    SiteEntity siteEntity = new SiteEntity();
    siteEntity.setSiteBody("""
        [{"id":3,"type":"CONTAINER","children":[{"id":9,"type":"WINDOW"}]},{"id":11,"type":"WINDOW"}]
        """);
    when(siteDAO.findByKey(siteKey)).thenReturn(siteEntity);
    PortalConfig site = new PortalConfig();
    Container siteLayout = container(new Application("9"), new Application("11"));
    site.setPortalLayout(siteLayout);
    when(layoutService.getPortalConfig(siteKey)).thenReturn(site);
    when(entityManagerService.getEntityManager()).thenReturn(entityManager);
    when(entityManager.contains(any())).thenReturn(true);

    LayoutApplicationReferenceUpgradePlugin applicationReferenceUpgradePlugin =
                                                                              new LayoutApplicationReferenceUpgradePlugin(cacheService,
                                                                                                                          settingService,
                                                                                                                          portletInstanceService,
                                                                                                                          windowDAO,
                                                                                                                          layoutService,
                                                                                                                          layoutStorage,
                                                                                                                          pageDAO,
                                                                                                                          siteDAO,
                                                                                                                          entityManagerService,
                                                                                                                          initParams);
    applicationReferenceUpgradePlugin.processUpgrade(null, null);

    verify(layoutService).save(page);
    assertEquals(List.of("7"), storageIds(pageContainer));
    verify(entityManager, times(3)).detach(any());
    verify(layoutService, never()).getPage(pageWithoutWindow);

    ArgumentCaptor<PortalConfig> savedSite = ArgumentCaptor.forClass(PortalConfig.class);
    verify(layoutService).save(savedSite.capture());
    assertSame(site, savedSite.getValue());
    assertEquals(List.of("9"), storageIds(site.getPortalLayout()));

    String windowType = WindowEntity.class.getName();
    verify(layoutStorage).deletePermissions(windowType, 10L);
    verify(layoutStorage).deletePermissions(windowType, 11L);
    verify(layoutStorage).deletePermissions(windowType, 12L);
    verify(layoutStorage, times(3)).deletePermissions(anyString(), anyLong());
    verify(windowDAO).deleteById(12L);
    verify(windowDAO, times(1)).deleteById(anyLong());
    verify(windowDAO, never()).deleteByContentId(anyString());
    verify(portletPreferencesCache).clearCache();
  }

  /**
   * A layout that cannot be saved keeps its window: the window is not deleted
   * as one no layout holds, and the upgrade fails so that it runs again.
   */
  @Test
  @SneakyThrows
  public void processUpgradeWithRemovalKeepsWindowOfLayoutNotSaved() {
    when(initParams.getObjectParamValues(ApplicationReferenceUpgrade.class)).thenReturn(Collections.singletonList(applicationModification));
    when(portletInstanceService.getPortletInstances()).thenReturn(Collections.emptyList());
    when(applicationModification.isRemoval()).thenReturn(true);
    when(applicationModification.getOldContentId()).thenReturn(oldContentId);
    when(applicationModification.isUpgradePages()).thenReturn(true);
    when(windowDAO.findIdsByContentIds(List.of(oldContentId), 0, 0)).thenReturn(List.of(10L));
    PageKey pageKey = PageKey.parse("portal::global::withWindow");
    when(pageDAO.findByQuery(null, null, null, 0, 0)).thenReturn(listAccess(pageKey));
    when(pageDAO.findByKey(pageKey)).thenReturn(pageEntity("""
        [{"id":10,"type":"WINDOW"}]
        """));
    when(layoutService.getPage(pageKey)).thenThrow(new IllegalStateException("not readable"));

    LayoutApplicationReferenceUpgradePlugin applicationReferenceUpgradePlugin =
                                                                              new LayoutApplicationReferenceUpgradePlugin(cacheService,
                                                                                                                          settingService,
                                                                                                                          portletInstanceService,
                                                                                                                          windowDAO,
                                                                                                                          layoutService,
                                                                                                                          layoutStorage,
                                                                                                                          pageDAO,
                                                                                                                          siteDAO,
                                                                                                                          entityManagerService,
                                                                                                                          initParams);
    assertThrows(IllegalStateException.class, () -> applicationReferenceUpgradePlugin.processUpgrade(null, null));

    verify(windowDAO, never()).deleteById(anyLong());
    verify(layoutStorage, never()).deletePermissions(anyString(), anyLong());
    verify(portletPreferencesCache).clearCache();
  }

  /**
   * A window is not deleted as one no layout holds while a layout body could
   * not be read: that layout may hold it, and would keep its id.
   */
  @Test
  @SneakyThrows
  public void processUpgradeWithRemovalKeepsWindowsWhenALayoutIsUnread() {
    PageKey unreadPage = PageKey.parse("portal::global::unread");
    mockRemoval(List.of(12L), unreadPage);
    when(pageDAO.findByKey(unreadPage)).thenReturn(pageEntity("[{not json"));

    newPlugin().processUpgrade(null, null);

    verify(layoutService, never()).getPage(any(PageKey.class));
    verify(windowDAO, never()).deleteById(anyLong());
    verify(layoutStorage, never()).deletePermissions(anyString(), anyLong());
  }

  /**
   * A window a layout body holds and the model of that layout does not is
   * kept: deleting it would leave its id in that body.
   */
  @Test
  @SneakyThrows
  public void processUpgradeWithRemovalKeepsWindowMissingFromLayoutModel() {
    PageKey pageKey = PageKey.parse("portal::global::withoutModelWindow");
    mockRemoval(List.of(10L), pageKey);
    when(pageDAO.findByKey(pageKey)).thenReturn(pageEntity("""
        [{"id":10,"type":"WINDOW"}]
        """));
    when(layoutService.getPage(pageKey)).thenReturn(new Page());

    newPlugin().processUpgrade(null, null);

    verify(layoutService, never()).save(any(Page.class));
    verify(windowDAO, never()).deleteById(anyLong());
    verify(layoutStorage, never()).deletePermissions(anyString(), anyLong());
  }

  /**
   * A removal whose layout cannot be saved does not stop the next removals:
   * every entry is processed, its catalog instance included, and the upgrade
   * fails once at the end so that it runs again.
   */
  @Test
  @SneakyThrows
  public void processUpgradeWithRemovalProcessesEveryEntryBeforeFailing() {
    ApplicationReferenceUpgrade failingRemoval = removal(oldContentId);
    String otherContentId = "otherApp/otherContentId";
    ApplicationReferenceUpgrade otherRemoval = removal(otherContentId);
    when(initParams.getObjectParamValues(ApplicationReferenceUpgrade.class)).thenReturn(List.of(failingRemoval, otherRemoval));
    PortletInstance otherInstance = new PortletInstance();
    otherInstance.setId(5L);
    otherInstance.setContentId(otherContentId);
    when(portletInstanceService.getPortletInstances()).thenReturn(List.of(otherInstance));
    when(windowDAO.findIdsByContentIds(List.of(oldContentId), 0, 0)).thenReturn(List.of(10L));
    when(windowDAO.findIdsByContentIds(List.of(otherContentId), 0, 0)).thenReturn(List.of(20L));
    when(windowDAO.find(20L)).thenReturn(window(otherContentId));
    PageKey pageKey = PageKey.parse("portal::global::withWindow");
    when(pageDAO.findByQuery(null, null, null, 0, 0)).thenReturn(listAccess(pageKey));
    when(pageDAO.findByKey(pageKey)).thenReturn(pageEntity("""
        [{"id":10,"type":"WINDOW"}]
        """));
    when(layoutService.getPage(pageKey)).thenThrow(new IllegalStateException("not readable"));

    assertThrows(IllegalStateException.class, () -> newPlugin().processUpgrade(null, null));

    verify(windowDAO).deleteById(20L);
    verify(windowDAO, never()).deleteById(10L);
    verify(portletInstanceService).deletePortletInstance(5L);
  }

  /**
   * A window held by no layout when the layouts were read is read again at its
   * turn: one deleted or moved to another content id meanwhile is left alone.
   */
  @Test
  @SneakyThrows
  public void processUpgradeWithRemovalRereadsWindowHeldByNoLayout() {
    mockRemoval(List.of(12L, 13L));
    when(windowDAO.find(12L)).thenReturn(null);
    when(windowDAO.find(13L)).thenReturn(window("movedApp/movedContentId"));

    newPlugin().processUpgrade(null, null);

    verify(windowDAO, never()).deleteById(anyLong());
    verify(layoutStorage, never()).deletePermissions(anyString(), anyLong());
  }

  /**
   * A window held by no layout whose re-read fails does not stop the others
   * nor the next entries, and the upgrade fails once at the end.
   */
  @Test
  @SneakyThrows
  public void processUpgradeWithRemovalContinuesWhenWindowRereadFails() {
    mockRemoval(List.of(12L, 13L));
    when(windowDAO.find(12L)).thenThrow(new IllegalStateException("not readable"));
    when(windowDAO.find(13L)).thenReturn(window(oldContentId));

    assertThrows(IllegalStateException.class, () -> newPlugin().processUpgrade(null, null));

    verify(windowDAO).deleteById(13L);
    verify(windowDAO, never()).deleteById(12L);
    verify(portletPreferencesCache).clearCache();
  }

  private WindowEntity window(String contentId) {
    WindowEntity window = new WindowEntity();
    window.setContentId(contentId);
    return window;
  }

  private ApplicationReferenceUpgrade removal(String contentId) {
    ApplicationReferenceUpgrade removal = new ApplicationReferenceUpgrade();
    removal.setModificationType(ApplicationReferenceUpgrade.ApplicationReferenceModificationType.REMOVE.name());
    removal.setOldContentId(contentId);
    return removal;
  }

  private void mockRemoval(List<Long> windowIds, PageKey... pageKeys) {
    when(initParams.getObjectParamValues(ApplicationReferenceUpgrade.class)).thenReturn(Collections.singletonList(applicationModification));
    when(portletInstanceService.getPortletInstances()).thenReturn(Collections.emptyList());
    when(applicationModification.isRemoval()).thenReturn(true);
    when(applicationModification.getOldContentId()).thenReturn(oldContentId);
    when(applicationModification.isUpgradePages()).thenReturn(true);
    when(windowDAO.findIdsByContentIds(List.of(oldContentId), 0, 0)).thenReturn(windowIds);
    when(pageDAO.findByQuery(null, null, null, 0, 0)).thenReturn(listAccess(pageKeys));
  }

  private LayoutApplicationReferenceUpgradePlugin newPlugin() {
    return new LayoutApplicationReferenceUpgradePlugin(cacheService,
                                                       settingService,
                                                       portletInstanceService,
                                                       windowDAO,
                                                       layoutService,
                                                       layoutStorage,
                                                       pageDAO,
                                                       siteDAO,
                                                       entityManagerService,
                                                       initParams);
  }

  private Container container(ModelObject... children) {
    Container container = new Container();
    container.setChildren(new java.util.ArrayList<>(List.of(children)));
    return container;
  }

  private List<String> storageIds(Container container) {
    return container.getChildren().stream().map(ModelObject::getStorageId).toList();
  }

  private PageEntity pageEntity(String body) {
    PageEntity pageEntity = new PageEntity();
    pageEntity.setPageBody(body);
    return pageEntity;
  }

  private ListAccess<PageKey> listAccess(PageKey... pageKeys) {
    return new ListAccess<>() {
      @Override
      public PageKey[] load(int offset, int limit) {
        return pageKeys;
      }

      @Override
      public int getSize() {
        return pageKeys.length;
      }
    };
  }

}

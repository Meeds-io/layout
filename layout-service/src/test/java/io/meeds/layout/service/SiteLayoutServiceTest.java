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

import static io.meeds.layout.util.ContainerTemplateFixtures.CONTAINER;
import static io.meeds.layout.util.ContainerTemplateFixtures.OTHER_TEMPLATE;
import static io.meeds.layout.util.ContainerTemplateFixtures.PAGE_LAYOUT;
import static io.meeds.layout.util.ContainerTemplateFixtures.SITE_LAYOUT;
import static io.meeds.layout.util.ContainerTemplateFixtures.STORED;
import static io.meeds.layout.util.ContainerTemplateFixtures.templated;
import static io.meeds.layout.util.ContainerTemplateFixtures.templates;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.InOrder;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import org.exoplatform.commons.ObjectAlreadyExistsException;
import org.exoplatform.commons.exception.ObjectNotFoundException;
import org.exoplatform.container.ExoContainerContext;
import org.exoplatform.portal.config.UserPortalConfig;
import org.exoplatform.portal.config.UserPortalConfigService;
import org.exoplatform.portal.config.model.Application;
import org.exoplatform.portal.config.model.ApplicationState;
import org.exoplatform.portal.config.model.Container;
import org.exoplatform.portal.config.model.ModelObject;
import org.exoplatform.portal.config.model.ModelStyle;
import org.exoplatform.portal.config.model.Page;
import org.exoplatform.portal.config.model.PageBody;
import org.exoplatform.portal.config.model.PersistentApplicationState;
import org.exoplatform.portal.config.model.PortalConfig;
import org.exoplatform.portal.config.model.TransientApplicationState;
import org.exoplatform.portal.config.serialize.model.SiteLayout;
import org.exoplatform.portal.mop.SiteKey;
import org.exoplatform.portal.mop.SiteType;
import org.exoplatform.portal.mop.importer.ImportMode;
import org.exoplatform.portal.mop.page.PageContext;
import org.exoplatform.portal.mop.page.PageKey;
import org.exoplatform.portal.mop.service.LayoutService;
import org.exoplatform.portal.mop.service.NavigationService;
import org.exoplatform.portal.mop.user.UserPortal;
import org.exoplatform.portal.pom.spi.portlet.Portlet;
import org.exoplatform.services.listener.ListenerService;
import org.exoplatform.services.resources.LocaleConfig;
import org.exoplatform.services.resources.LocaleConfigService;
import org.exoplatform.services.resources.impl.LocaleConfigImpl;

import io.meeds.common.ContainerTransactional;
import io.meeds.layout.model.NodeLabel;
import io.meeds.layout.model.PermissionUpdateModel;
import io.meeds.layout.model.PortletInstanceContext;
import io.meeds.layout.model.PortletInstancePreference;
import io.meeds.layout.model.SiteCreateModel;
import io.meeds.layout.model.SitePropertiesUpdate;
import io.meeds.layout.model.SiteUpdateModel;
import io.meeds.layout.util.LayoutPermissionValidator;
import io.meeds.social.translation.service.TranslationService;

import lombok.SneakyThrows;

@SpringBootTest(classes = {
  SiteLayoutService.class,
})
@ExtendWith(MockitoExtension.class)
public class SiteLayoutServiceTest {

  private static final String     TEST_USER = "testuser";

  private static final String     GUESTS_GROUP = "/platform/guests";

  private static final List<String> REFUSED_PERMISSIONS = List.of("Everyone",
                                                                  "*:Everyone",
                                                                  "manager:Everyone",
                                                                  GUESTS_GROUP,
                                                                  "*:" + GUESTS_GROUP);

  private static final SiteKey    SITE_KEY  = SiteKey.portal("test");

  private static final String     DRAFT_SITE_NAME = "portal_test_draft_testuser";

  private static final SiteKey    DRAFT_SITE_KEY  = new SiteKey(PortalConfig.DRAFT, DRAFT_SITE_NAME);

  @MockitoBean
  private LayoutService           layoutService;

  @MockitoBean
  private NavigationService       navigationService;

  @MockitoBean
  private UserPortalConfigService portalConfigService;

  @MockitoBean
  private LayoutAclService        aclService;

  @MockitoBean
  private LocaleConfigService     localeConfigService;

  @MockitoBean
  private PortletInstanceService  portletInstanceService;

  @MockitoBean
  private ListenerService         listenerService;

  @MockitoBean
  private NavigationLayoutService navigationLayoutService;

  @MockitoBean
  private TranslationService      translationService;

  @MockitoBean
  private PortletService          portletService;

  @Autowired
  private SiteLayoutService       siteLayoutService;

  @Mock
  private PortalConfig            portalConfig;

  @Test
  @SneakyThrows
  public void getSiteById() {
    assertThrows(ObjectNotFoundException.class, () -> siteLayoutService.getSite(2l, TEST_USER));
    when(layoutService.getPortalConfig(2l)).thenReturn(portalConfig);
    when(portalConfig.getType()).thenReturn(SITE_KEY.getTypeName());
    when(portalConfig.getName()).thenReturn(SITE_KEY.getName());
    assertThrows(IllegalAccessException.class, () -> siteLayoutService.getSite(2l, TEST_USER));
    when(aclService.canViewSite(SITE_KEY, TEST_USER)).thenReturn(true);
    assertEquals(portalConfig, siteLayoutService.getSite(2l, TEST_USER));
  }

  @Test
  @SneakyThrows
  public void getSiteByKey() {
    assertThrows(ObjectNotFoundException.class, () -> siteLayoutService.getSite(SITE_KEY, TEST_USER));
    when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(portalConfig);
    assertThrows(IllegalAccessException.class, () -> siteLayoutService.getSite(SITE_KEY, TEST_USER));
    when(aclService.canViewSite(SITE_KEY, TEST_USER)).thenReturn(true);
    assertEquals(portalConfig, siteLayoutService.getSite(SITE_KEY, TEST_USER));
  }

  /**
   * The site layout editor publishes its draft back over the same site: the
   * draft's windows are built with the draft property, which a preference
   * plugin that must keep a window's own setting there reads.
   */
  @Test
  @SneakyThrows
  public void createDraftSiteGeneratesPreferencesForADraft() {
    Application application = new Application("12");
    application.setState(new TransientApplicationState("app-center/AppCenterMyApplicationsPortlet"));
    Container portalLayout = new Container();
    portalLayout.setTemplate("system:/groovy/portal/webui/container/UIContainer.gtmpl");
    portalLayout.setChildren(new ArrayList<>(List.of(application)));
    PortalConfig site = new PortalConfig(PortalConfig.PORTAL_TYPE, SITE_KEY.getName());
    site.setPortalLayout(portalLayout);
    when(aclService.canEditSite(SITE_KEY, TEST_USER)).thenReturn(true);
    when(aclService.canViewSite(SITE_KEY, TEST_USER)).thenReturn(true);
    when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(site);
    when(aclService.canEditSite(argThat((PortalConfig draftSite) -> DRAFT_SITE_NAME.equals(draftSite.getName())),
                                eq(TEST_USER))).thenReturn(true);

    SiteKey draftSiteKey = siteLayoutService.createDraftSite(SITE_KEY, TEST_USER);

    assertEquals(new SiteKey(PortalConfig.DRAFT, "portal_test_draft_" + TEST_USER), draftSiteKey);
    verify(portletInstanceService).expandPortletPreferences(any(Application.class),
                                                            argThat(context -> context != null
                                                                               && !context.isExport()
                                                                               && context.getProperties() != null
                                                                               && "true".equals(context.getProperties()
                                                                                                       .get(PortletInstanceContext.DRAFT_PROPERTY))));
    verify(layoutService).create(argThat((PortalConfig draftSite) -> draftSite.getName().equals(draftSiteKey.getName())));
  }

  @Test
  @SneakyThrows
  public void createDraftSite() {
    PortalConfig existingDraftSite = mockDraftSiteCreation();
    when(aclService.canEditSite(argThat((PortalConfig draftSite) -> DRAFT_SITE_NAME.equals(draftSite.getName())),
                                eq(TEST_USER))).thenReturn(true);

    assertEquals(DRAFT_SITE_KEY, siteLayoutService.createDraftSite(SITE_KEY, TEST_USER));
    verify(layoutService).remove(existingDraftSite);
    verify(layoutService).create(argThat((PortalConfig draftSite) -> DRAFT_SITE_NAME.equals(draftSite.getName())
                                                                   && PortalConfig.DRAFT.equals(draftSite.getType())));
  }

  /**
   * The draft's name could also be another existing user's draft of another
   * site, so the user can't edit it: a draft of that name is kept, and none is
   * created that the user couldn't open.
   */
  @Test
  @SneakyThrows
  public void createDraftSiteWhenItsNameIsAnotherUsersDraft() {
    mockDraftSiteCreation();

    IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                                                      () -> siteLayoutService.createDraftSite(SITE_KEY, TEST_USER));
    assertEquals("layout.siteDraftNameConflict", exception.getMessage());
    verify(layoutService, never()).remove(any(PortalConfig.class));
    verify(layoutService, never()).create(any(PortalConfig.class));
  }

  /**
   * The removal runs from a listener's thread, where only the annotation binds
   * the container: the annotation-removed mutant passes every other test, which
   * calls the un-advised seam.
   */
  @Test
  @SneakyThrows
  public void deleteUserDraftSitesBindsTheContainer() {
    assertTrue(SiteLayoutService.class.getMethod("deleteUserDraftSites", String.class)
                                      .isAnnotationPresent(ContainerTransactional.class));
  }

  /**
   * The draft sites are listed unpaged: a page of the label order could skip
   * a draft that shares its label with another one.
   */
  @Test
  public void removeUserDraftSites() {
    PortalConfig otherUserDraftSite = new PortalConfig(PortalConfig.DRAFT, "portal_x_draft_doe");
    PortalConfig ownedDraftSite = new PortalConfig(PortalConfig.DRAFT, "portal_x_draft_john");
    PortalConfig ambiguousDraftSite = new PortalConfig(PortalConfig.DRAFT, "portal_team_draft_draft_john");
    PortalConfig suffixOwnerDraftSite = new PortalConfig(PortalConfig.DRAFT, "portal_x_draft_doe_john");
    PortalConfig longerOwnerDraftSite = new PortalConfig(PortalConfig.DRAFT, "portal_x_draft_johnny");
    when(layoutService.getSites(argThat(filter -> filter != null && filter.getSiteType() == SiteType.DRAFT
                                                  && filter.getOffset() == 0 && filter.getLimit() == 0)))
                                                                                                         .thenReturn(List.of(otherUserDraftSite,
                                                                                                                             ownedDraftSite,
                                                                                                                             ambiguousDraftSite,
                                                                                                                             suffixOwnerDraftSite,
                                                                                                                             longerOwnerDraftSite));

    siteLayoutService.removeUserDraftSites("john");

    verify(layoutService).remove(ownedDraftSite);
    verify(layoutService).remove(ambiguousDraftSite);
    verify(layoutService, never()).remove(otherUserDraftSite);
    verify(layoutService, never()).remove(suffixOwnerDraftSite);
    verify(layoutService, never()).remove(longerOwnerDraftSite);
    verify(layoutService).getSites(any());
  }

  @Test
  public void removeUserDraftSitesWhenOneRemovalFails() {
    PortalConfig failingDraftSite = new PortalConfig(PortalConfig.DRAFT, "portal_x_draft_john");
    PortalConfig otherDraftSite = new PortalConfig(PortalConfig.DRAFT, "portal_y_draft_john");
    when(layoutService.getSites(any())).thenReturn(List.of(failingDraftSite, otherDraftSite));
    doThrow(new IllegalStateException("store down")).when(layoutService).remove(failingDraftSite);

    siteLayoutService.removeUserDraftSites("john");

    verify(layoutService).remove(otherDraftSite);
  }

  /**
   * The removal of a deleted user's draft sites matches the name the draft
   * creation gives them, built by LayoutDraftService#draftSiteName.
   */
  @Test
  public void removeUserDraftSitesMatchesTheDraftSiteNameBuilder() {
    PortalConfig liveSite = new PortalConfig(PortalConfig.GROUP_TYPE, "/spaces/team");
    PortalConfig ownedDraftSite = new PortalConfig(PortalConfig.DRAFT, LayoutDraftService.draftSiteName(liveSite, "john"));
    PortalConfig otherUserDraftSite = new PortalConfig(PortalConfig.DRAFT, LayoutDraftService.draftSiteName(liveSite, "doe"));
    when(layoutService.getSites(any())).thenReturn(List.of(ownedDraftSite, otherUserDraftSite));

    siteLayoutService.removeUserDraftSites("john");

    verify(layoutService).remove(ownedDraftSite);
    verify(layoutService, never()).remove(otherUserDraftSite);
  }

  @Test
  public void removeUserDraftSitesWithoutUsername() {
    siteLayoutService.removeUserDraftSites(null);
    siteLayoutService.removeUserDraftSites("");

    verify(layoutService, never()).getSites(any());
  }

  @Test
  @SneakyThrows
  public void createSiteWhenAlreadyExists() {
    SiteCreateModel createModel = mock(SiteCreateModel.class);
    when(createModel.getPortalConfig()).thenReturn(portalConfig);
    when(portalConfig.getName()).thenReturn(SITE_KEY.getName());
    assertThrows(IllegalAccessException.class, () -> siteLayoutService.createSite(createModel, TEST_USER));

    when(aclService.canAddSite(TEST_USER)).thenReturn(true);

    when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(portalConfig);
    assertThrows(ObjectAlreadyExistsException.class, () -> siteLayoutService.createSite(createModel, TEST_USER));
  }

  @Test
  @SneakyThrows
  public void createSite() {
    SiteCreateModel createModel = mock(SiteCreateModel.class);
    when(createModel.getPortalConfig()).thenReturn(portalConfig);
    when(portalConfig.getName()).thenReturn(SITE_KEY.getName());
    assertThrows(IllegalAccessException.class, () -> siteLayoutService.createSite(createModel, TEST_USER));

    when(aclService.canAddSite(TEST_USER)).thenReturn(true);

    long siteTemplateId = 7l;
    String siteTemplate = "siteTemplate";
    when(createModel.getSiteId()).thenReturn(siteTemplateId);
    PortalConfig templatePortalConfig = mock(PortalConfig.class);
    when(layoutService.getPortalConfig(siteTemplateId)).thenReturn(templatePortalConfig);
    when(templatePortalConfig.getType()).thenReturn(PortalConfig.PORTAL_TEMPLATE);
    when(templatePortalConfig.getName()).thenReturn(siteTemplate);

    String description = "description";
    String uploadId = "56632";
    when(portalConfig.getLabel()).thenReturn(SITE_KEY.getTypeName());
    when(portalConfig.getDescription()).thenReturn(description);
    when(portalConfig.isDisplayed()).thenReturn(true);
    when(portalConfig.getDisplayOrder()).thenReturn(22);
    when(portalConfig.getBannerUploadId()).thenReturn(uploadId);
    when(aclService.getAdministratorsGroup()).thenReturn("administrators");
    doAnswer(invocation -> {
      when(layoutService.getPortalConfig(invocation.getArgument(1, SiteKey.class))).thenReturn(portalConfig);
      return null;
    }).when(portalConfigService)
      .createSiteFromTemplate(SiteKey.portalTemplate(siteTemplate), SITE_KEY);

    siteLayoutService.createSite(createModel, TEST_USER);
    verify(layoutService).save(portalConfig);
    verify(portalConfig).setDescription(description);
    verify(portalConfig).setDisplayed(true);
    verify(portalConfig).setDisplayOrder(22);
    verify(portalConfig).setBannerUploadId(uploadId);
    verify(portalConfig).setEditPermission("*:administrators");
    verify(portalConfig).setAccessPermissions(argThat(p -> p[0].equals("*:administrators")));

    when(portalConfig.isDisplayed()).thenReturn(false);
    when(portalConfig.getBannerUploadId()).thenReturn(null);
    when(portalConfig.getAccessPermissions()).thenReturn(new String[] { "accessPermission" });
    when(portalConfig.getEditPermission()).thenReturn("editPermission");

    when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(null);
    doAnswer(invocation -> {
      when(layoutService.getPortalConfig(invocation.getArgument(1, SiteKey.class))).thenReturn(portalConfig);
      return null;
    }).when(portalConfigService)
      .createSiteFromTemplate(SiteKey.portalTemplate(siteTemplate), SITE_KEY);
    siteLayoutService.createSite(createModel, TEST_USER);

    verify(portalConfig).setAccessPermissions(argThat(p -> p[0].equals("accessPermission")));
    verify(portalConfig).setEditPermission("editPermission");
    verify(portalConfig).setDisplayed(false);
    verify(portalConfig).setDisplayOrder(0);
  }

  @Test
  @SneakyThrows
  public void createSiteRefusesAnInvalidEditPermission() {
    SiteCreateModel createModel = mock(SiteCreateModel.class);
    when(createModel.getPortalConfig()).thenReturn(portalConfig);
    when(portalConfig.getName()).thenReturn(SITE_KEY.getName());
    when(aclService.canAddSite(TEST_USER)).thenReturn(true);
    when(aclService.getGuestsGroup()).thenReturn(GUESTS_GROUP);
    when(createModel.getSiteId()).thenReturn(7l);
    PortalConfig templatePortalConfig = mock(PortalConfig.class);
    when(layoutService.getPortalConfig(7l)).thenReturn(templatePortalConfig);

    for (String permission : REFUSED_PERMISSIONS) {
      when(portalConfig.getEditPermission()).thenReturn(permission);
      assertEquals(LayoutPermissionValidator.INVALID_EDIT_PERMISSION,
                   assertThrows(IllegalArgumentException.class,
                                () -> siteLayoutService.createSite(createModel, TEST_USER)).getMessage(),
                   permission);
    }
    verify(portalConfigService, never()).createSiteFromTemplate(any(), any());
    verify(layoutService, never()).save(any(PortalConfig.class));
  }

  @Test
  @SneakyThrows
  public void createSiteKeepsTheEditPermissionOfTheDuplicatedSite() {
    SiteCreateModel createModel = mock(SiteCreateModel.class);
    when(createModel.getPortalConfig()).thenReturn(portalConfig);
    when(portalConfig.getName()).thenReturn(SITE_KEY.getName());
    when(portalConfig.getEditPermission()).thenReturn("*:" + GUESTS_GROUP);
    when(aclService.canAddSite(TEST_USER)).thenReturn(true);
    when(aclService.getGuestsGroup()).thenReturn(GUESTS_GROUP);
    when(createModel.getSiteId()).thenReturn(7l);
    PortalConfig duplicatedSite = mock(PortalConfig.class);
    when(duplicatedSite.getType()).thenReturn(PortalConfig.PORTAL_TYPE);
    when(duplicatedSite.getName()).thenReturn("duplicated");
    when(duplicatedSite.getEditPermission()).thenReturn(GUESTS_GROUP);
    when(layoutService.getPortalConfig(7l)).thenReturn(duplicatedSite);
    PortalConfig createdSite = new PortalConfig(SITE_KEY.getTypeName(), SITE_KEY.getName());
    doAnswer(invocation -> {
      when(layoutService.getPortalConfig(invocation.getArgument(1, SiteKey.class))).thenReturn(createdSite);
      return null;
    }).when(portalConfigService)
      .createSiteFromTemplate(SiteKey.portal("duplicated"), SITE_KEY);

    siteLayoutService.createSite(createModel, TEST_USER);

    verify(layoutService).save(createdSite);
    assertEquals("*:" + GUESTS_GROUP, createdSite.getEditPermission());
  }

  @Test
  @SneakyThrows
  public void createSiteWhenTheTemplateLayoutIsUnresolved() {
    SiteCreateModel createModel = mock(SiteCreateModel.class);
    when(createModel.getPortalConfig()).thenReturn(portalConfig);
    when(portalConfig.getName()).thenReturn(SITE_KEY.getName());
    when(aclService.canAddSite(TEST_USER)).thenReturn(true);
    when(createModel.getSiteId()).thenReturn(7l);
    PortalConfig templatePortalConfig = mock(PortalConfig.class);
    when(layoutService.getPortalConfig(7l)).thenReturn(templatePortalConfig);
    when(templatePortalConfig.isLayoutUnresolved()).thenReturn(true);
    lenient().when(templatePortalConfig.getType()).thenReturn(PortalConfig.PORTAL_TEMPLATE);
    lenient().when(templatePortalConfig.getName()).thenReturn("siteTemplate");

    assertThrows(SiteLayoutUnresolvedException.class, () -> siteLayoutService.createSite(createModel, TEST_USER));

    verify(portalConfigService, never()).createSiteFromTemplate(any(), any());
  }

  @Test
  @SneakyThrows
  public void getSiteLayout() {
    when(aclService.canViewSite(SITE_KEY, TEST_USER)).thenReturn(true);
    when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(portalConfig);
    SiteLayout siteLayout = new SiteLayout();
    when(portalConfig.getPortalLayout()).thenReturn(siteLayout);

    assertEquals(siteLayout, siteLayoutService.getSiteLayout(SITE_KEY, TEST_USER));
  }

  @Test
  @SneakyThrows
  public void getSiteLayoutWhenTheSiteLayoutIsUnresolved() {
    when(aclService.canViewSite(SITE_KEY, TEST_USER)).thenReturn(true);
    when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(portalConfig);
    when(portalConfig.isLayoutUnresolved()).thenReturn(true);
    lenient().when(portalConfig.getPortalLayout()).thenReturn(new SiteLayout());

    assertThrows(SiteLayoutUnresolvedException.class, () -> siteLayoutService.getSiteLayout(SITE_KEY, TEST_USER));
  }

  @Test
  @SneakyThrows
  public void createDraftSiteWhenTheSiteLayoutIsUnresolved() {
    when(aclService.canEditSite(SITE_KEY, TEST_USER)).thenReturn(true);
    when(aclService.canViewSite(SITE_KEY, TEST_USER)).thenReturn(true);
    when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(portalConfig);
    when(portalConfig.isLayoutUnresolved()).thenReturn(true);
    lenient().when(portalConfig.clone()).thenReturn(mock(PortalConfig.class));
    lenient().when(portalConfig.getPortalLayout()).thenReturn(new SiteLayout());

    assertThrows(SiteLayoutUnresolvedException.class, () -> siteLayoutService.createDraftSite(SITE_KEY, TEST_USER));

    verify(layoutService, never()).create(any(PortalConfig.class));
    verify(layoutService, never()).remove(any(PortalConfig.class));
  }

  @Test
  @SneakyThrows
  public void updateSite() {
    SiteUpdateModel updateModel = mock(SiteUpdateModel.class);
    when(updateModel.getSiteType()).thenReturn(SITE_KEY.getTypeName());
    when(updateModel.getSiteName()).thenReturn(SITE_KEY.getName());
    assertThrows(ObjectNotFoundException.class, () -> siteLayoutService.updateSite(updateModel, TEST_USER));

    when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(portalConfig);
    assertThrows(IllegalAccessException.class, () -> siteLayoutService.updateSite(updateModel, TEST_USER));

    when(aclService.canEditSite(SITE_KEY, TEST_USER)).thenReturn(true);

    when(updateModel.getSiteLabel()).thenReturn("label");
    when(updateModel.getSiteDescription()).thenReturn("description");
    when(updateModel.isDisplayed()).thenReturn(true);
    when(updateModel.getDisplayOrder()).thenReturn(22);
    when(updateModel.getBannerUploadId()).thenReturn("56632");
    siteLayoutService.updateSite(updateModel, TEST_USER);
    verify(layoutService).save(portalConfig);
    verify(layoutService, never()).removeSiteBanner(any());
    verify(portalConfig).setDisplayOrder(22);

    when(updateModel.isDisplayed()).thenReturn(false);
    when(updateModel.isBannerRemoved()).thenReturn(true);
    when(portalConfig.getBannerFileId()).thenReturn(336l);
    siteLayoutService.updateSite(updateModel, TEST_USER);
    verify(layoutService, times(2)).save(portalConfig);
    verify(layoutService).removeSiteBanner(SITE_KEY.getName());
    verify(portalConfig).setDisplayOrder(0);
  }

  @Test
  @SneakyThrows
  public void updateSiteAndPermissionsKeepsEveryPropertyTheCallerDidNotState() {
    PortalConfig stored = storedSiteProperties();
    SitePropertiesUpdate labelOnly = new SitePropertiesUpdate("New", null, null, null, null, null);
    assertThrows(ObjectNotFoundException.class,
                 () -> siteLayoutService.updateSiteAndPermissions(SITE_KEY, labelOnly, null, TEST_USER));
    when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(stored);
    assertThrows(IllegalAccessException.class,
                 () -> siteLayoutService.updateSiteAndPermissions(SITE_KEY, labelOnly, null, TEST_USER));
    verify(layoutService, never()).save(any(PortalConfig.class));

    when(aclService.canEditSite(SITE_KEY, TEST_USER)).thenReturn(true);
    defaultLocale(Locale.FRENCH);
    siteLayoutService.updateSiteAndPermissions(SITE_KEY, labelOnly, null, TEST_USER);

    verify(layoutService, times(1)).save(stored);
    assertEquals("New", stored.getLabel());
    assertEquals("Old description", stored.getDescription());
    assertEquals("fa-old", stored.getIcon());
    assertTrue(stored.isDisplayed());
    assertEquals(3, stored.getDisplayOrder());
    assertArrayEquals(new String[] { "*:/platform/users" }, stored.getAccessPermissions());
    assertEquals("*:/platform/administrators", stored.getEditPermission());
    assertEquals(0, stored.getBannerFileId());
    verify(layoutService, never()).removeSiteBanner(any());
    verify(translationService).saveTranslationLabel("site", 3L, "label", Locale.FRENCH, "New");
    verify(translationService, never()).saveTranslationLabel(any(), anyLong(), eq("description"), any(), any());

    siteLayoutService.updateSiteAndPermissions(SITE_KEY,
                                               new SitePropertiesUpdate(null, " ", "fa-new", false, null, true),
                                               null,
                                               TEST_USER);
    assertEquals("New", stored.getLabel());
    assertNull(stored.getDescription());
    assertEquals("fa-new", stored.getIcon());
    assertFalse(stored.isDisplayed());
    assertEquals(0, stored.getDisplayOrder());
    verify(layoutService, never()).removeSiteBanner(any());
    verify(translationService).saveTranslationLabel("site", 3L, "description", Locale.FRENCH, " ");
    verify(translationService, times(1)).saveTranslationLabel(any(), anyLong(), eq("label"), any(), any());
  }

  /**
   * The permissions are written first, then the properties, so a failure on
   * the properties leaves the permissions written: they are put back by a
   * third save carrying the stored values, and nothing is translated.
   */
  @Test
  @SneakyThrows
  public void updateSiteAndPermissionsWritesPermissionsFirstAndPutsThemBackWhenThePropertiesFail() {
    PortalConfig stored = storedSiteProperties();
    when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(stored);
    when(aclService.canEditSite(SITE_KEY, TEST_USER)).thenReturn(true);
    defaultLocale(Locale.ENGLISH);
    when(translationService.getTranslationLabel("site", 3L, "label", Locale.ENGLISH)).thenReturn("Ancien");
    List<String> saves = new ArrayList<>();
    boolean[] propertiesSaveFails = { true };
    doAnswer(invocation -> {
      PortalConfig saved = invocation.getArgument(0, PortalConfig.class);
      saves.add(saved.getEditPermission() + "|" + String.join(",", saved.getAccessPermissions()) + "|" + saved.getLabel());
      if (propertiesSaveFails[0] && saves.size() == 2) {
        throw new IllegalStateException("properties save failed");
      }
      return null;
    }).when(layoutService).save(stored);
    PermissionUpdateModel permissions = new PermissionUpdateModel(SITE_KEY.getTypeName(),
                                                                  SITE_KEY.getName(),
                                                                  List.of("Everyone"),
                                                                  "*:/platform/web-contributors");
    SitePropertiesUpdate properties = new SitePropertiesUpdate("New", null, null, null, null, null);

    assertEquals("properties save failed",
                 assertThrows(IllegalStateException.class,
                              () -> siteLayoutService.updateSiteAndPermissions(SITE_KEY, properties, permissions, TEST_USER)).getMessage());
    assertEquals(List.of("*:/platform/web-contributors|Everyone|Old",
                         "*:/platform/web-contributors|Everyone|New",
                         "*:/platform/administrators|*:/platform/users|New"),
                 saves);
    InOrder translations = inOrder(translationService);
    translations.verify(translationService).saveTranslationLabel("site", 3L, "label", Locale.ENGLISH, "New");
    translations.verify(translationService).saveTranslationLabel("site", 3L, "label", Locale.ENGLISH, "Ancien");
    verify(translationService, never()).saveTranslationLabel(any(), anyLong(), eq("description"), any(), any());

    saves.clear();
    propertiesSaveFails[0] = false;
    siteLayoutService.updateSiteAndPermissions(SITE_KEY, properties, permissions, TEST_USER);
    assertEquals(List.of("*:/platform/web-contributors|Everyone|New", "*:/platform/web-contributors|Everyone|New"), saves);
    verify(translationService, times(2)).saveTranslationLabel("site", 3L, "label", Locale.ENGLISH, "New");
    verify(translationService, times(1)).saveTranslationLabel("site", 3L, "label", Locale.ENGLISH, "Ancien");
  }

  /**
   * The edit right is checked once, before the first write: handing it to a
   * group the caller is not in applies, alone or with properties, as the
   * permissions drawer's own request does
   */
  @Test
  @SneakyThrows
  public void updateSiteAndPermissionsHandsTheEditRightToAGroupTheCallerIsNotIn() {
    PortalConfig stored = storedSiteProperties();
    stored.setEditPermission("manager:/spaces/marketing");
    when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(stored);
    when(aclService.canEditSite(SITE_KEY, TEST_USER)).thenAnswer(i -> "manager:/spaces/marketing".equals(stored.getEditPermission()));
    List<String> saves = new ArrayList<>();
    doAnswer(invocation -> {
      PortalConfig saved = invocation.getArgument(0, PortalConfig.class);
      saves.add(saved.getEditPermission() + "|" + saved.getLabel());
      return null;
    }).when(layoutService).save(stored);
    PermissionUpdateModel handOver = new PermissionUpdateModel(SITE_KEY.getTypeName(), SITE_KEY.getName(), null, "*:/platform/administrators");

    siteLayoutService.updateSiteAndPermissions(SITE_KEY, new SitePropertiesUpdate("New", null, null, null, null, null), handOver, TEST_USER);
    assertEquals(List.of("*:/platform/administrators|Old", "*:/platform/administrators|New"), saves);
    assertEquals("*:/platform/administrators", stored.getEditPermission());

    stored.setEditPermission("manager:/spaces/marketing");
    saves.clear();
    siteLayoutService.updateSiteAndPermissions(SITE_KEY, new SitePropertiesUpdate(null, null, null, null, null, null), handOver, TEST_USER);
    assertEquals(List.of("*:/platform/administrators|New", "*:/platform/administrators|New"), saves);
  }

  /**
   * The meta site is the one the sites administration form never lets out of
   * the sites menu: hiding it is refused, before any write
   */
  @Test
  @SneakyThrows
  public void updateSiteAndPermissionsRefusesToHideTheMetaSite() {
    PortalConfig stored = storedSiteProperties();
    when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(stored);
    when(aclService.canEditSite(SITE_KEY, TEST_USER)).thenReturn(true);
    when(portalConfigService.getMetaPortal()).thenReturn(SITE_KEY.getName());
    PermissionUpdateModel permissions = new PermissionUpdateModel(SITE_KEY.getTypeName(), SITE_KEY.getName(), List.of("Everyone"), null);

    assertEquals(SiteLayoutService.DISPLAYED_NOT_ACCEPTED,
                 assertThrows(IllegalArgumentException.class,
                              () -> siteLayoutService.updateSiteAndPermissions(SITE_KEY,
                                                                               new SitePropertiesUpdate(null, null, null, false, null, null),
                                                                               permissions,
                                                                               TEST_USER)).getMessage());
    verify(layoutService, never()).save(any(PortalConfig.class));
    assertTrue(stored.isDisplayed());

    siteLayoutService.updateSiteAndPermissions(SITE_KEY, new SitePropertiesUpdate(null, null, null, true, null, null), null, TEST_USER);
    assertTrue(stored.isDisplayed());
    assertEquals(3, stored.getDisplayOrder());

    when(portalConfigService.getMetaPortal()).thenReturn("other");
    siteLayoutService.updateSiteAndPermissions(SITE_KEY, new SitePropertiesUpdate(null, null, null, false, null, null), null, TEST_USER);
    assertFalse(stored.isDisplayed());
  }

  /**
   * A creation that fails after the site was instantiated from its template
   * removes that site, so the name is free for a retry: made removable first,
   * since the template's clone is not, and left whole when that save fails
   */
  @Test
  @SneakyThrows
  public void createSiteRemovesTheSiteItCreatedWhenTheFinalSaveFails() {
    SiteCreateModel createModel = mock(SiteCreateModel.class);
    when(createModel.getPortalConfig()).thenReturn(portalConfig);
    when(portalConfig.getName()).thenReturn(SITE_KEY.getName());
    when(aclService.canAddSite(TEST_USER)).thenReturn(true);
    when(createModel.getSiteId()).thenReturn(7L);
    PortalConfig templatePortalConfig = mock(PortalConfig.class);
    when(layoutService.getPortalConfig(7L)).thenReturn(templatePortalConfig);
    when(templatePortalConfig.getType()).thenReturn(PortalConfig.PORTAL_TEMPLATE);
    when(templatePortalConfig.getName()).thenReturn("basic");
    when(aclService.getAdministratorsGroup()).thenReturn("administrators");
    PortalConfig created = mock(PortalConfig.class);
    doAnswer(invocation -> {
      when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(created);
      return null;
    }).when(portalConfigService).createSiteFromTemplate(SiteKey.portalTemplate("basic"), SITE_KEY);
    int[] saves = { 0 };
    doAnswer(invocation -> {
      if (saves[0]++ == 0) {
        throw new IllegalStateException("Error while saving site image file");
      }
      return null;
    }).when(layoutService).save(created);

    assertEquals("Error while saving site image file",
                 assertThrows(IllegalStateException.class, () -> siteLayoutService.createSite(createModel, TEST_USER)).getMessage());
    InOrder removal = inOrder(created, navigationService, layoutService);
    removal.verify(created).setBannerUploadId(null);
    removal.verify(created).setRemovable(true);
    removal.verify(layoutService).save(created);
    removal.verify(navigationService).destroyNavigation(SITE_KEY);
    removal.verify(layoutService).removePages(SITE_KEY);
    removal.verify(layoutService).remove(created);

    when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(null);
    doThrow(new IllegalStateException("Error while saving site image file")).when(layoutService).save(created);
    assertEquals("Error while saving site image file",
                 assertThrows(IllegalStateException.class, () -> siteLayoutService.createSite(createModel, TEST_USER)).getMessage());
    verify(navigationService, times(1)).destroyNavigation(SITE_KEY);
    verify(layoutService, times(1)).removePages(SITE_KEY);
    verify(layoutService, times(1)).remove(created);
  }

  @Test
  @SneakyThrows
  public void updateSiteAndPermissionsLeavesThePropertiesWhenThePermissionsAreRefused() {
    PortalConfig stored = storedSiteProperties();
    when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(stored);
    when(aclService.canEditSite(SITE_KEY, TEST_USER)).thenReturn(true);
    doThrow(new IllegalStateException("permissions save failed")).when(layoutService).save(stored);
    PermissionUpdateModel permissions = new PermissionUpdateModel(SITE_KEY.getTypeName(), SITE_KEY.getName(), List.of("Everyone"), null);

    assertThrows(IllegalStateException.class,
                 () -> siteLayoutService.updateSiteAndPermissions(SITE_KEY,
                                                                  new SitePropertiesUpdate("New", null, null, null, null, null),
                                                                  permissions,
                                                                  TEST_USER));
    verify(layoutService, times(1)).save(stored);
    assertEquals("Old", stored.getLabel());
    verify(translationService, never()).saveTranslationLabel(any(), anyLong(), any(), any(), any());
  }

  /**
   * A translation write that fails sits between the permissions and the
   * properties: the permissions are put back, the properties never written,
   * and the translation returned to what it held, a blank when it held none
   */
  @Test
  @SneakyThrows
  public void updateSiteAndPermissionsPutsThePermissionsBackWhenATranslationWriteFails() {
    PortalConfig stored = storedSiteProperties();
    when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(stored);
    when(aclService.canEditSite(SITE_KEY, TEST_USER)).thenReturn(true);
    defaultLocale(Locale.ENGLISH);
    List<String> saves = new ArrayList<>();
    doAnswer(invocation -> {
      PortalConfig saved = invocation.getArgument(0, PortalConfig.class);
      saves.add(saved.getEditPermission() + "|" + String.join(",", saved.getAccessPermissions()) + "|" + saved.getLabel());
      return null;
    }).when(layoutService).save(stored);
    doThrow(new IllegalStateException("translation failed")).when(translationService)
                                                              .saveTranslationLabel("site", 3L, "label", Locale.ENGLISH, "New");
    PermissionUpdateModel permissions = new PermissionUpdateModel(SITE_KEY.getTypeName(), SITE_KEY.getName(), List.of("Everyone"), null);

    assertEquals("translation failed",
                 assertThrows(IllegalStateException.class,
                              () -> siteLayoutService.updateSiteAndPermissions(SITE_KEY,
                                                                               new SitePropertiesUpdate("New", "Desc", null, null, null, null),
                                                                               permissions,
                                                                               TEST_USER)).getMessage());
    assertEquals(List.of("*:/platform/administrators|Everyone|Old", "*:/platform/administrators|*:/platform/users|Old"), saves);
    verify(translationService).deleteTranslationLabel("site", 3L, "label", Locale.ENGLISH);
    verify(translationService, never()).deleteTranslationLabel(any(), anyLong(), eq("description"), any());
    verify(translationService, never()).saveTranslationLabel(any(), anyLong(), eq("description"), any(), any());
  }

  /**
   * A put-back that fails itself neither hides the first failure nor stops
   * the other put-backs: the permissions go first, then each translation
   * attempted, the one whose write failed included, and the exception raised
   * is the one that stopped the update
   */
  @Test
  @SneakyThrows
  public void updateSiteAndPermissionsRaisesTheFirstFailureWhenAPutBackFailsToo() {
    PortalConfig stored = storedSiteProperties();
    when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(stored);
    when(aclService.canEditSite(SITE_KEY, TEST_USER)).thenReturn(true);
    defaultLocale(Locale.ENGLISH);
    List<String> saves = new ArrayList<>();
    doAnswer(invocation -> {
      PortalConfig saved = invocation.getArgument(0, PortalConfig.class);
      saves.add(saved.getEditPermission() + "|" + String.join(",", saved.getAccessPermissions()) + "|" + saved.getLabel());
      if (saves.size() == 2) {
        throw new IllegalStateException("put-back save failed");
      }
      return null;
    }).when(layoutService).save(stored);
    doThrow(new IllegalStateException("description failed")).when(translationService)
                                                              .saveTranslationLabel("site", 3L, "description", Locale.ENGLISH, "Desc");
    doThrow(new IllegalStateException("put-back delete failed")).when(translationService)
                                                                 .deleteTranslationLabel("site", 3L, "label", Locale.ENGLISH);
    PermissionUpdateModel permissions = new PermissionUpdateModel(SITE_KEY.getTypeName(), SITE_KEY.getName(), List.of("Everyone"), null);

    assertEquals("description failed",
                 assertThrows(IllegalStateException.class,
                              () -> siteLayoutService.updateSiteAndPermissions(SITE_KEY,
                                                                               new SitePropertiesUpdate("New", "Desc", null, null, null, null),
                                                                               permissions,
                                                                               TEST_USER)).getMessage());
    assertEquals(List.of("*:/platform/administrators|Everyone|Old", "*:/platform/administrators|*:/platform/users|Old"), saves);
    InOrder putBacks = inOrder(layoutService, translationService);
    putBacks.verify(layoutService, times(2)).save(stored);
    putBacks.verify(translationService).deleteTranslationLabel("site", 3L, "label", Locale.ENGLISH);
    putBacks.verify(translationService).deleteTranslationLabel("site", 3L, "description", Locale.ENGLISH);
  }

  @Test
  @SneakyThrows
  public void restoreSite() {
    assertThrows(ObjectNotFoundException.class,
                 () -> siteLayoutService.restoreSite(SITE_KEY, ImportMode.CONSERVE, true, true, true, TEST_USER));

    when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(portalConfig);
    assertThrows(IllegalAccessException.class,
                 () -> siteLayoutService.restoreSite(SITE_KEY, ImportMode.CONSERVE, true, true, true, TEST_USER));
    when(aclService.canEditSite(SITE_KEY, TEST_USER)).thenReturn(true);

    assertThrows(IllegalStateException.class,
                 () -> siteLayoutService.restoreSite(SITE_KEY, ImportMode.CONSERVE, true, true, true, TEST_USER));
    when(portalConfigService.canRestore(SITE_KEY.getTypeName(), SITE_KEY.getName())).thenReturn(true);

    siteLayoutService.restoreSite(SITE_KEY, ImportMode.OVERWRITE, true, false, true, TEST_USER);
    verify(portalConfigService).restoreSite(SITE_KEY.getTypeName(),
                                            SITE_KEY.getName(),
                                            ImportMode.OVERWRITE,
                                            true,
                                            false,
                                            true);
  }

  @Test
  @SneakyThrows
  public void restoreSiteRefreshesTheSearchIndexOfItsPages() {
    when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(portalConfig);
    when(aclService.canEditSite(SITE_KEY, TEST_USER)).thenReturn(true);
    when(portalConfigService.canRestore(SITE_KEY.getTypeName(), SITE_KEY.getName())).thenReturn(true);
    PageKey reachablePageKey = SITE_KEY.page("reachable");
    PageKey unreachablePageKey = SITE_KEY.page("unreachable");
    // A page that only a node of another site leads to
    PageKey otherSitePageKey = SITE_KEY.page("otherSite");
    Page unreachablePage = mock(Page.class);
    when(layoutService.findPages(SITE_KEY)).thenReturn(List.of(new PageContext(reachablePageKey, null),
                                                               new PageContext(unreachablePageKey, null),
                                                               new PageContext(otherSitePageKey, null)));
    when(layoutService.getPage(unreachablePageKey)).thenReturn(unreachablePage);

    siteLayoutService.restoreSite(SITE_KEY, ImportMode.OVERWRITE, true, false, false, TEST_USER);
    verify(navigationLayoutService, never()).getReachablePages(SITE_KEY);
    verify(listenerService, never()).broadcast(any(String.class), any(), any());

    // The restore removes the last node of a page of the site
    when(navigationLayoutService.getReachablePages(SITE_KEY)).thenReturn(Set.of(reachablePageKey, unreachablePageKey),
                                                                       Set.of(reachablePageKey));
    siteLayoutService.restoreSite(SITE_KEY, ImportMode.RESTORE_DEFAULTS, false, true, true, TEST_USER);
    verify(listenerService).broadcast(PageLayoutService.PAGE_UPDATED_EVENT, TEST_USER, reachablePageKey.format());
    verify(listenerService).broadcast(NavigationLayoutService.PAGE_UNREACHABLE_EVENT, siteLayoutService, unreachablePage);
    verify(listenerService, never()).broadcast(PageLayoutService.PAGE_UPDATED_EVENT, TEST_USER, unreachablePageKey.format());
    verify(listenerService).broadcast(PageLayoutService.PAGE_UPDATED_EVENT, TEST_USER, otherSitePageKey.format());

    // A navigation restore leaves the content of the pages as it is
    clearInvocations(listenerService);
    when(navigationLayoutService.getReachablePages(SITE_KEY)).thenReturn(Set.of(reachablePageKey));
    siteLayoutService.restoreSite(SITE_KEY, ImportMode.RESTORE_DEFAULTS, false, false, true, TEST_USER);
    verify(listenerService).broadcast(PageLayoutService.PAGE_UPDATED_EVENT, TEST_USER, reachablePageKey.format());
    verify(listenerService, never()).broadcast(PageLayoutService.PAGE_UPDATED_EVENT, TEST_USER, otherSitePageKey.format());
    verify(listenerService, never()).broadcast(any(String.class), any(), any(Page.class));
  }

  @Test
  @SneakyThrows
  public void restoreSiteIsDoneWhenTheSearchIndexCantBeRefreshed() {
    when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(portalConfig);
    when(aclService.canEditSite(SITE_KEY, TEST_USER)).thenReturn(true);
    when(portalConfigService.canRestore(SITE_KEY.getTypeName(), SITE_KEY.getName())).thenReturn(true);

    // The navigation can't be read after the restore
    doReturn(Set.of()).doThrow(new IllegalStateException("navigation")).when(navigationLayoutService).getReachablePages(SITE_KEY);
    siteLayoutService.restoreSite(SITE_KEY, ImportMode.RESTORE_DEFAULTS, false, true, false, TEST_USER);
    verify(portalConfigService).restoreSite(SITE_KEY.getTypeName(),
                                            SITE_KEY.getName(),
                                            ImportMode.RESTORE_DEFAULTS,
                                            false,
                                            true,
                                            false);

    // The navigation can't be read before the restore
    doThrow(new IllegalStateException("navigation")).when(navigationLayoutService).getReachablePages(SITE_KEY);
    siteLayoutService.restoreSite(SITE_KEY, ImportMode.RESTORE_DEFAULTS, false, false, true, TEST_USER);
    verify(portalConfigService).restoreSite(SITE_KEY.getTypeName(),
                                            SITE_KEY.getName(),
                                            ImportMode.RESTORE_DEFAULTS,
                                            false,
                                            false,
                                            true);
    verify(listenerService, never()).broadcast(any(String.class), any(), any());
  }

  @Test
  @SneakyThrows
  public void updateSiteLayoutValidatesStyles() {
    // The site layout save path validates its style values like the page one, icon colour hex-only
    PortalConfig site = mock(PortalConfig.class);
    SiteLayout siteLayout = new SiteLayout();
    ModelStyle style = new ModelStyle();
    siteLayout.setCssStyle(style);
    when(site.getPortalLayout()).thenReturn(siteLayout);

    when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(portalConfig);
    when(aclService.canEditSite(SITE_KEY, TEST_USER)).thenReturn(true);

    style.setTextColor("eval('alert(`XSS in site text CSS style`)')");
    assertThrows(IllegalArgumentException.class,
                 () -> siteLayoutService.updateSiteLayout(SITE_KEY, site, false, TEST_USER));
    style.setTextColor("#20282C");

    style.setIconColor("rgb(1, 2, 3)");
    assertThrows(IllegalArgumentException.class,
                 () -> siteLayoutService.updateSiteLayout(SITE_KEY, site, false, TEST_USER));
    verify(layoutService, never()).save(any(PortalConfig.class));

    style.setIconColor("#AABBCC");
    siteLayoutService.updateSiteLayout(SITE_KEY, site, false, TEST_USER);
    verify(portalConfig).setPortalLayout(siteLayout);
    verify(layoutService).save(portalConfig);
  }

  @Test
  @SneakyThrows
  public void updateSiteLayoutStripsTheProtectedPreferencesBeforeTheStorageReset() {
    PortalConfig site = mock(PortalConfig.class);
    SiteLayout siteLayout = new SiteLayout();
    when(site.getPortalLayout()).thenReturn(siteLayout);
    when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(portalConfig);
    when(aclService.canEditSite(SITE_KEY, TEST_USER)).thenReturn(true);

    for (boolean publish : new boolean[] { true, false }) {
      org.mockito.Mockito.clearInvocations(portletService, portalConfig, layoutService);
      siteLayoutService.updateSiteLayout(SITE_KEY, site, publish, TEST_USER);

      org.mockito.InOrder inOrder = org.mockito.Mockito.inOrder(portletService, portalConfig, layoutService);
      inOrder.verify(portletService).stripProtectedPreferences(List.of(siteLayout));
      if (publish) {
        inOrder.verify(portalConfig).resetStorage();
      } else {
        inOrder.verify(portalConfig).checkStorage();
      }
      inOrder.verify(layoutService).save(portalConfig);
    }
  }

  @Test
  @SneakyThrows
  public void updateSiteLayoutAcceptsStickySectionScrollColors() {
    // a sticky Topbar or Sidebar stores its two on-scroll colours as one "<top>@<middle>" background value
    PortalConfig site = mock(PortalConfig.class);
    SiteLayout siteLayout = new SiteLayout();
    Container stickySection = new Container();
    ModelStyle style = new ModelStyle();
    stickySection.setCssStyle(style);
    siteLayout.setChildren(new ArrayList<>(List.of(stickySection)));
    when(site.getPortalLayout()).thenReturn(siteLayout);

    when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(portalConfig);
    when(aclService.canEditSite(SITE_KEY, TEST_USER)).thenReturn(true);

    style.setBackgroundColor("#FFF@eval(1)");
    assertThrows(IllegalArgumentException.class,
                 () -> siteLayoutService.updateSiteLayout(SITE_KEY, site, false, TEST_USER));
    style.setBackgroundColor("#FFFFFF@#20282C@#000000");
    assertThrows(IllegalArgumentException.class,
                 () -> siteLayoutService.updateSiteLayout(SITE_KEY, site, false, TEST_USER));
    verify(layoutService, never()).save(any(PortalConfig.class));

    style.setBackgroundColor("#FFFFFF@#20282C");
    siteLayoutService.updateSiteLayout(SITE_KEY, site, false, TEST_USER);
    verify(layoutService).save(portalConfig);
  }

  @Test
  @SneakyThrows
  public void updateSiteLayoutDraftKeepsHeldStorageIds() {
    PortalConfig storedSite = storedSite();
    Container storedLayout = storedSite.getPortalLayout();
    SiteLayout submittedLayout = siteLayout("100",
                                            container("101", container("102", window("200"), newWindow())),
                                            container("103", container("104", new PageBody("105")), container(null)));

    siteLayoutService.updateSiteLayout(SITE_KEY, submittedSite(submittedLayout), false, TEST_USER);

    assertNotSame(storedLayout, storedSite.getPortalLayout());
    assertEquals("100", storedSite.getPortalLayout().getStorageId());
    verify(layoutService).save(storedSite);
  }

  @Test
  @SneakyThrows
  public void updateSiteLayoutDraftKeepsTheStoredTemplateOfAHeldContainer() {
    PortalConfig storedSite = storedSite();
    SiteLayout storedLayout = siteLayout("100", templated("101", STORED, templated("102", "Banner")), new PageBody("105"));
    storedLayout.setTemplate(SITE_LAYOUT);
    storedSite.setPortalLayout(storedLayout);
    SiteLayout submittedLayout = siteLayout("100",
                                            templated("101",
                                                      OTHER_TEMPLATE,
                                                      templated("102", OTHER_TEMPLATE),
                                                      templated(null, OTHER_TEMPLATE, templated(null, OTHER_TEMPLATE)),
                                                      templated(null, "SidebarCell"),
                                                      // The id of the stored page body is no container's
                                                      templated("105", OTHER_TEMPLATE)));
    submittedLayout.setTemplate(OTHER_TEMPLATE);

    siteLayoutService.updateSiteLayout(SITE_KEY, submittedSite(submittedLayout), false, TEST_USER);

    assertEquals(List.of(SITE_LAYOUT, STORED, "Banner", CONTAINER, CONTAINER, "SidebarCell", CONTAINER),
                 templates(List.of(storedSite.getPortalLayout())));
  }

  /**
   * The storage reset of the publication clears the storage ids the stored
   * templates are found by
   */
  @Test
  @SneakyThrows
  public void updateSiteLayoutPublicationKeepsTheStoredTemplates() {
    PortalConfig storedSite = storedSite();
    storedSite.getPortalLayout().setTemplate(SITE_LAYOUT);
    SiteLayout draftLayout = siteLayout("300", templated("301", STORED));
    draftLayout.setTemplate("GridContainer");
    draftSite(TEST_USER, true, draftLayout);
    SiteLayout submittedLayout = siteLayout("300",
                                            templated("301", OTHER_TEMPLATE),
                                            templated(null, OTHER_TEMPLATE),
                                            templated("101", OTHER_TEMPLATE));
    submittedLayout.setTemplate(OTHER_TEMPLATE);

    publish(submittedSite(submittedLayout));

    // The live site's container 101 is stored with no template
    assertEquals(Arrays.asList("GridContainer", STORED, CONTAINER, null),
                 templates(List.of(storedSite.getPortalLayout())));
  }

  /**
   * A site whose root is stored with the container template: a draft save, then
   * its publication, of the layout the editor arranges it into
   */
  @Test
  @SneakyThrows
  public void updateSiteLayoutGivesTheRootTheSiteLayoutItIsSentWith() {
    PortalConfig storedSite = storedSite();
    storedSite.getPortalLayout().setTemplate(CONTAINER);
    SiteLayout draftLayout = siteLayout("300", window("400"));
    draftLayout.setTemplate(CONTAINER);
    PortalConfig draftSite = draftSite(TEST_USER, true, draftLayout);
    when(aclService.canEditSite(draftSite.getSiteKey(), TEST_USER)).thenReturn(true);
    List<String> arranged = templates(List.of(arrangedLayout(null)));

    siteLayoutService.updateSiteLayout(draftSite.getSiteKey(),
                                       submittedSite(arrangedLayout("300", window("400"))),
                                       false,
                                       TEST_USER);

    assertEquals(arranged, templates(List.of(draftSite.getPortalLayout())));

    publish(submittedSite(arrangedLayout("300", window("400"))));

    assertEquals(arranged, templates(List.of(storedSite.getPortalLayout())));
  }

  @Test
  @SneakyThrows
  public void updateSiteLayoutKeepsTheStoredTemplateOfARootSentWithAnotherTemplate() {
    PortalConfig storedSite = storedSite();
    storedSite.getPortalLayout().setTemplate(CONTAINER);
    SiteLayout submittedLayout = siteLayout("100");
    submittedLayout.setTemplate(PAGE_LAYOUT);

    siteLayoutService.updateSiteLayout(SITE_KEY, submittedSite(submittedLayout), false, TEST_USER);

    assertEquals(List.of(CONTAINER), templates(List.of(storedSite.getPortalLayout())));
  }

  @Test
  @SneakyThrows
  public void updateSiteLayoutKeepsTheStoredTemplateOfAContainerSentWithTheSiteLayout() {
    PortalConfig storedSite = storedSite();
    SiteLayout storedLayout = siteLayout("100", templated("101", STORED));
    storedLayout.setTemplate(CONTAINER);
    storedSite.setPortalLayout(storedLayout);
    SiteLayout submittedLayout = siteLayout("100", templated("101", SITE_LAYOUT));
    submittedLayout.setTemplate(SITE_LAYOUT);

    siteLayoutService.updateSiteLayout(SITE_KEY, submittedSite(submittedLayout), false, TEST_USER);

    assertEquals(List.of(SITE_LAYOUT, STORED), templates(List.of(storedSite.getPortalLayout())));
  }

  @Test
  public void updateSiteLayoutDraftRefusesWindowNotHeldBySite() {
    assertSiteDraftRefused(siteLayout("100",
                                      container("101", container("102", window("200"), window("99"))),
                                      container("103", container("104", new PageBody("105")))));
  }

  @Test
  public void updateSiteLayoutDraftRefusesContainerNotHeldBySite() {
    assertSiteDraftRefused(siteLayout("100",
                                      container("101", container("102", window("200"))),
                                      container("103", container("104", new PageBody("105"))),
                                      container("98")));
  }

  @Test
  public void updateSiteLayoutDraftRefusesRootNotHeldBySite() {
    assertSiteDraftRefused(siteLayout("98",
                                      container("101", container("102", window("200"))),
                                      container("103", container("104", new PageBody("105")))));
  }

  @Test
  public void updateSiteLayoutDraftRefusesBodyNotHeldBySite() {
    assertSiteDraftRefused(siteLayout("100",
                                      container("101", container("102", window("200"))),
                                      container("103", container("104", new PageBody("98")))));
  }

  /**
   * A site whose stored root container is missing is read with an empty layout,
   * never a null one, as the stored site here, with no layout set, holds: no id
   * is held, so the layout a resolved site accepts is refused.
   */
  @Test
  public void updateSiteLayoutDraftRefusesStorageIdsOnUnresolvedSite() {
    PortalConfig storedSite = new PortalConfig(SITE_KEY.getTypeName(), SITE_KEY.getName());
    when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(storedSite);
    when(aclService.canEditSite(SITE_KEY, TEST_USER)).thenReturn(true);
    assertNull(storedSite.getPortalLayout().getStorageId());
    assertTrue(storedSite.getPortalLayout().getChildren().isEmpty());

    assertSiteDraftRefused(storedSite,
                           siteLayout("100",
                                      container("101", container("102", window("200"))),
                                      container("103", container("104", new PageBody("105")))));
  }

  @Test
  @SneakyThrows
  public void updateSiteLayoutPublishesDraftElements() {
    PortalConfig storedSite = storedSite();
    // The published layout is the draft site's: its elements are stored under
    // the draft site the editor works on and are copied by the publication
    draftSite(TEST_USER, true, publishedLayout());

    publish(submittedSite(publishedLayout()));

    assertNull(storedSite.getPortalLayout().getStorageId());
    verify(layoutService).save(storedSite);
    verify(listenerService).broadcast(SiteLayoutService.SITE_PUBLISHED_EVENT, TEST_USER, SITE_KEY);
  }

  @Test
  @SneakyThrows
  public void updateSiteLayoutPublishesElementsHeldBySite() {
    PortalConfig storedSite = storedSite();
    SiteLayout submittedLayout = siteLayout("100",
                                            container("101", container("102", window("200"), newWindow())),
                                            container("103", container("104", new PageBody("105")), container(null)));

    publish(submittedSite(submittedLayout));

    assertNull(storedSite.getPortalLayout().getStorageId());
    verify(layoutService).save(storedSite);
    verify(listenerService).broadcast(SiteLayoutService.SITE_PUBLISHED_EVENT, TEST_USER, SITE_KEY);
  }

  @Test
  public void updateSiteLayoutPublishRefusesWindowHeldByNeitherSiteNorDraft() {
    storedSite();
    draftSite(TEST_USER, true, publishedLayout());
    SiteLayout submittedLayout = publishedLayout();
    ((Container) ((Container) submittedLayout.getChildren().get(0)).getChildren().get(0)).getChildren().add(window("99"));
    assertSitePublishRefused(submittedLayout);
  }

  @Test
  public void updateSiteLayoutPublishRefusesWindowOfAnotherSite() {
    storedSite();
    assertSitePublishRefused(siteLayout("100",
                                        container("101", container("102", window("200"), window("99"))),
                                        container("103", container("104", new PageBody("105")))));
  }

  @Test
  public void updateSiteLayoutPublishRefusesWindowStateNotHeld() {
    storedSite();
    assertSitePublishRefused(siteLayout("100",
                                        container("101", container("102", window("200", "99"))),
                                        container("103", container("104", new PageBody("105")))));
  }

  @Test
  public void updateSiteLayoutPublishRefusesWindowStateWithoutStorageId() {
    storedSite();
    assertSitePublishRefused(siteLayout("100",
                                        container("101", container("102", window(null, "99"))),
                                        container("103", container("104", new PageBody("105")))));
  }

  @Test
  public void updateSiteLayoutPublishRefusesWindowNotHeldWithTransientState() {
    storedSite();
    Application window = newWindow();
    window.setStorageId("99");
    assertSitePublishRefused(siteLayout("100",
                                        container("101", container("102", window)),
                                        container("103", container("104", new PageBody("105")))));
  }

  @Test
  public void updateSiteLayoutPublishRefusesContainerNotHeld() {
    storedSite();
    assertSitePublishRefused(siteLayout("100",
                                        container("101", container("102", window("200"))),
                                        container("103", container("104", new PageBody("105"))),
                                        container("98")));
  }

  @Test
  public void updateSiteLayoutPublishRefusesDraftWindowsWhenUserCannotEditDraft() {
    storedSite();
    draftSite(TEST_USER, false, publishedLayout());
    assertSitePublishRefused(publishedLayout());
  }

  @Test
  public void updateSiteLayoutPublishRefusesWindowOfAnotherUsersDraft() {
    storedSite();
    draftSite("otheruser", true, publishedLayout());
    assertSitePublishRefused(publishedLayout());
  }

  @Test
  @SneakyThrows
  public void publishingASiteLayoutBroadcastsThePublishedEventAndADraftSaveDoesNot() {
    PortalConfig site = mock(PortalConfig.class);
    when(site.getPortalLayout()).thenReturn(new SiteLayout());
    when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(portalConfig);
    when(aclService.canEditSite(SITE_KEY, TEST_USER)).thenReturn(true);

    siteLayoutService.updateSiteLayout(SITE_KEY, site, false, TEST_USER);
    verify(portalConfig).checkStorage();
    verify(listenerService, never()).broadcast(any(String.class), any(), any());

    siteLayoutService.updateSiteLayout(SITE_KEY, site, true, TEST_USER);
    verify(portalConfig).resetStorage();
    verify(listenerService).broadcast(SiteLayoutService.SITE_PUBLISHED_EVENT, TEST_USER, SITE_KEY);
  }

  @Test
  @SneakyThrows
  public void deleteSite() {
    assertThrows(ObjectNotFoundException.class, () -> siteLayoutService.deleteSite(SITE_KEY, TEST_USER));
    when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(portalConfig);
    assertThrows(IllegalAccessException.class, () -> siteLayoutService.deleteSite(SITE_KEY, TEST_USER));
    when(aclService.canEditSite(SITE_KEY, TEST_USER)).thenReturn(true);
    siteLayoutService.deleteSite(SITE_KEY, TEST_USER);
    verify(layoutService).remove(portalConfig);
  }

  @Test
  @SneakyThrows
  public void updateSitePermissions() {
    List<String> accessPermissions = Arrays.asList("access", "permissions");
    String editPermission = "edit permission";
    PermissionUpdateModel permissionModel = new PermissionUpdateModel(SITE_KEY.getTypeName(),
                                                                      SITE_KEY.getName(),
                                                                      accessPermissions,
                                                                      editPermission);
    assertThrows(ObjectNotFoundException.class,
                 () -> siteLayoutService.updateSitePermissions(permissionModel, TEST_USER));
    when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(portalConfig);
    assertThrows(IllegalAccessException.class,
                 () -> siteLayoutService.updateSitePermissions(permissionModel, TEST_USER));
    when(aclService.canEditSite(SITE_KEY, TEST_USER)).thenReturn(true);
    siteLayoutService.updateSitePermissions(permissionModel, TEST_USER);
    verify(layoutService).save(portalConfig);
    portalConfig.setAccessPermissions(argThat(p -> Arrays.asList("access", "permissions").equals(Arrays.asList(p))));
    portalConfig.setEditPermission(argThat(editPermission::equals));
  }

  @Test
  @SneakyThrows
  public void updateSitePermissionsRefusesAnInvalidEditPermission() {
    PortalConfig stored = new PortalConfig(SITE_KEY.getTypeName(), SITE_KEY.getName());
    stored.setEditPermission("*:/platform/users");
    stored.setAccessPermissions(new String[] { "*:/platform/users" });
    when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(stored);
    when(aclService.canEditSite(SITE_KEY, TEST_USER)).thenReturn(true);
    when(aclService.getGuestsGroup()).thenReturn(GUESTS_GROUP);

    for (String permission : REFUSED_PERMISSIONS) {
      PermissionUpdateModel permissionModel = new PermissionUpdateModel(SITE_KEY.getTypeName(),
                                                                        SITE_KEY.getName(),
                                                                        List.of("*:/platform/administrators"),
                                                                        permission);
      assertEquals(LayoutPermissionValidator.INVALID_EDIT_PERMISSION,
                   assertThrows(IllegalArgumentException.class,
                                () -> siteLayoutService.updateSitePermissions(permissionModel, TEST_USER)).getMessage(),
                   permission);
    }
    verify(layoutService, never()).save(any(PortalConfig.class));
    assertEquals("*:/platform/users", stored.getEditPermission());
    assertArrayEquals(new String[] { "*:/platform/users" }, stored.getAccessPermissions());
  }

  @Test
  @SneakyThrows
  public void updateSitePermissionsSavesAnAccessChangeWithTheStoredEditPermission() {
    PortalConfig stored = new PortalConfig(SITE_KEY.getTypeName(), SITE_KEY.getName());
    stored.setEditPermission("Everyone");
    when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(stored);
    when(aclService.canEditSite(SITE_KEY, TEST_USER)).thenReturn(true);

    siteLayoutService.updateSitePermissions(new PermissionUpdateModel(SITE_KEY.getTypeName(),
                                                                      SITE_KEY.getName(),
                                                                      List.of("*:/platform/users"),
                                                                      "Everyone"),
                                            TEST_USER);

    verify(layoutService).save(stored);
    assertEquals("Everyone", stored.getEditPermission());
    assertArrayEquals(new String[] { "*:/platform/users" }, stored.getAccessPermissions());
  }

  @Test
  @SneakyThrows
  public void getSiteLabels() {
    assertThrows(ObjectNotFoundException.class, () -> siteLayoutService.getSiteLabels(2l, TEST_USER));
    when(layoutService.getPortalConfig(2l)).thenReturn(portalConfig);
    when(portalConfig.getType()).thenReturn("PORTAL");
    when(portalConfig.getName()).thenReturn("test");

    assertThrows(IllegalAccessException.class, () -> siteLayoutService.getSiteLabels(2l, TEST_USER));
    when(aclService.canViewSite(new SiteKey(portalConfig.getType(), portalConfig.getName()),
                                TEST_USER))
                                           .thenReturn(true);

    LocaleConfig enLocaleConfig = new LocaleConfigImpl();
    enLocaleConfig.setLocale(Locale.ENGLISH);
    LocaleConfig frLocaleConfig = new LocaleConfigImpl();
    frLocaleConfig.setLocale(Locale.FRENCH);
    when(localeConfigService.getLocalConfigs()).thenReturn(Arrays.asList(enLocaleConfig, frLocaleConfig));
    UserPortalConfig userPortalConfig = mock(UserPortalConfig.class);
    UserPortal userPortal = mock(UserPortal.class);
    when(userPortalConfig.getUserPortal()).thenReturn(userPortal);
    when(portalConfigService.getUserPortalConfig("test", TEST_USER)).thenReturn(userPortalConfig);

    SiteKey siteKey = SiteKey.portal("test");
    when(userPortal.getPortalLabel(siteKey, enLocaleConfig.getLocale())).thenReturn("Test Name");
    when(userPortal.getPortalLabel(siteKey, frLocaleConfig.getLocale())).thenReturn("Nom pour le test");

    NodeLabel siteLabels = siteLayoutService.getSiteLabels(2l, TEST_USER);
    assertNotNull(siteLabels);
    assertNotNull(siteLabels.getLabels());
    assertNotNull(siteLabels.getSupportedLanguages());
    assertNotNull(siteLabels.getDefaultLanguage());
    assertEquals("en", siteLabels.getDefaultLanguage());
    assertEquals(2, siteLabels.getSupportedLanguages().size());
    assertTrue(siteLabels.getSupportedLanguages().containsKey(enLocaleConfig.getLocale().getLanguage()));
    assertTrue(siteLabels.getSupportedLanguages().containsKey(frLocaleConfig.getLocale().getLanguage()));
    assertEquals(2, siteLabels.getLabels().size());
    assertEquals("Test Name", siteLabels.getLabels().get(enLocaleConfig.getLocale().getLanguage()));
    assertEquals("Nom pour le test", siteLabels.getLabels().get(frLocaleConfig.getLocale().getLanguage()));
  }

  @Test
  @SneakyThrows
  public void getSiteDescriptions() {
    assertThrows(ObjectNotFoundException.class, () -> siteLayoutService.getSiteDescriptions(2l, TEST_USER));
    when(layoutService.getPortalConfig(2l)).thenReturn(portalConfig);
    when(portalConfig.getType()).thenReturn("PORTAL");
    when(portalConfig.getName()).thenReturn("test");

    assertThrows(IllegalAccessException.class, () -> siteLayoutService.getSiteDescriptions(2l, TEST_USER));
    when(aclService.canViewSite(new SiteKey(portalConfig.getType(), portalConfig.getName()),
                                TEST_USER))
                                           .thenReturn(true);

    LocaleConfig enLocaleConfig = new LocaleConfigImpl();
    enLocaleConfig.setLocale(Locale.ENGLISH);
    LocaleConfig frLocaleConfig = new LocaleConfigImpl();
    frLocaleConfig.setLocale(Locale.FRENCH);
    when(localeConfigService.getLocalConfigs()).thenReturn(Arrays.asList(enLocaleConfig, frLocaleConfig));
    UserPortalConfig userPortalConfig = mock(UserPortalConfig.class);
    UserPortal userPortal = mock(UserPortal.class);
    when(userPortalConfig.getUserPortal()).thenReturn(userPortal);
    when(portalConfigService.getUserPortalConfig("test", TEST_USER)).thenReturn(userPortalConfig);

    SiteKey siteKey = SiteKey.portal("test");
    when(userPortal.getPortalDescription(siteKey, enLocaleConfig.getLocale())).thenReturn("Test Description");
    when(userPortal.getPortalDescription(siteKey, frLocaleConfig.getLocale())).thenReturn("Description pour le test");

    NodeLabel siteLabels = siteLayoutService.getSiteDescriptions(2l, TEST_USER);
    assertNotNull(siteLabels);
    assertNotNull(siteLabels.getLabels());
    assertNotNull(siteLabels.getSupportedLanguages());
    assertNotNull(siteLabels.getDefaultLanguage());
    assertEquals("en", siteLabels.getDefaultLanguage());
    assertEquals(2, siteLabels.getSupportedLanguages().size());
    assertTrue(siteLabels.getSupportedLanguages().containsKey(enLocaleConfig.getLocale().getLanguage()));
    assertTrue(siteLabels.getSupportedLanguages().containsKey(frLocaleConfig.getLocale().getLanguage()));
    assertEquals(2, siteLabels.getLabels().size());
    assertEquals("Test Description", siteLabels.getLabels().get(enLocaleConfig.getLocale().getLanguage()));
    assertEquals("Description pour le test", siteLabels.getLabels().get(frLocaleConfig.getLocale().getLanguage()));
  }

  private PortalConfig mockDraftSiteCreation() {
    PortalConfig site = new PortalConfig(SITE_KEY.getTypeName(), SITE_KEY.getName());
    Container portalLayout = new Container();
    portalLayout.setTemplate("system:/groovy/portal/webui/container/UIContainer.gtmpl");
    portalLayout.setChildren(new ArrayList<>());
    site.setPortalLayout(portalLayout);
    when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(site);
    when(aclService.canEditSite(SITE_KEY, TEST_USER)).thenReturn(true);
    when(aclService.canViewSite(SITE_KEY, TEST_USER)).thenReturn(true);
    PortalConfig existingDraftSite = new PortalConfig(PortalConfig.DRAFT, DRAFT_SITE_NAME);
    when(layoutService.getPortalConfig(DRAFT_SITE_KEY)).thenReturn(existingDraftSite);
    return existingDraftSite;
  }

  @Test
  @SneakyThrows
  public void updateSiteApplicationPreferencesSetsTheValuesOverTheStoredOnesOnlyWhenAsked() {
    List<PortletInstancePreference> preferences = List.of(new PortletInstancePreference("limit", "6"));
    assertThrows(ObjectNotFoundException.class,
                 () -> siteLayoutService.updateSiteApplicationPreferences(SITE_KEY, 31, preferences, TEST_USER, true));
    PortalConfig site = new PortalConfig(PortalConfig.PORTAL_TYPE, "test");
    Application window = new Application("31");
    window.setState(new PersistentApplicationState("31"));
    Application otherWindow = new Application("33");
    otherWindow.setState(new PersistentApplicationState("33"));
    Container layout = new Container();
    layout.setChildren(new ArrayList<>(List.of(nested(nested(otherWindow)), nested(nested(window)))));
    site.setPortalLayout(layout);
    when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(site);
    assertThrows(IllegalAccessException.class,
                 () -> siteLayoutService.updateSiteApplicationPreferences(SITE_KEY, 31, preferences, TEST_USER, true));
    when(aclService.canEditSite(SITE_KEY, TEST_USER)).thenReturn(true);
    assertThrows(ObjectNotFoundException.class,
                 () -> siteLayoutService.updateSiteApplicationPreferences(SITE_KEY, 32, preferences, TEST_USER, true));
    Portlet stored = new Portlet();
    stored.setValue("viewTemplate", "NewsSlider");
    when(layoutService.load(window.getState())).thenReturn(stored);

    siteLayoutService.updateSiteApplicationPreferences(SITE_KEY, 31, preferences, TEST_USER, true);
    siteLayoutService.updateSiteApplicationPreferences(SITE_KEY, 31, preferences, TEST_USER, false);

    ArgumentCaptor<Portlet> saved = ArgumentCaptor.forClass(Portlet.class);
    verify(layoutService, times(2)).save(eq(window.getState()), saved.capture());
    verify(layoutService, never()).save(eq(otherWindow.getState()), any(Portlet.class));
    assertEquals("NewsSlider", saved.getAllValues().get(0).getPreference("viewTemplate").getValue());
    assertEquals("6", saved.getAllValues().get(0).getPreference("limit").getValue());
    assertNull(saved.getAllValues().get(1).getPreference("viewTemplate"));
    assertEquals("6", saved.getAllValues().get(1).getPreference("limit").getValue());
    verifyNoInteractions(listenerService);
  }

  @Test
  public void updateSiteApplicationPreferencesRefusesAProtectedPreferenceAndKeepsTheStoredOne() throws Exception {
    PortalConfig site = new PortalConfig(PortalConfig.PORTAL_TYPE, "test");
    Application window = new Application("31");
    window.setState(new PersistentApplicationState("31"));
    Container layout = new Container();
    layout.setChildren(new ArrayList<>(List.of(nested(window))));
    site.setPortalLayout(layout);
    when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(site);
    when(aclService.canEditSite(SITE_KEY, TEST_USER)).thenReturn(true);
    when(layoutService.getId(window.getState())).thenReturn("social/PeopleList");
    when(portletService.getProtectedPreferences("social/PeopleList")).thenReturn(Set.of("groupIds"));
    List<PortletInstancePreference> posted = List.of(new PortletInstancePreference("pageSize", "20"),
                                                     new PortletInstancePreference("groupIds", "[\"/spaces/hidden\"]"));

    assertThrows(IllegalAccessException.class,
                 () -> siteLayoutService.updateSiteApplicationPreferences(SITE_KEY, 31, posted, TEST_USER, true));
    assertThrows(IllegalAccessException.class,
                 () -> siteLayoutService.updateSiteApplicationPreferences(SITE_KEY, 31, posted, TEST_USER, false));
    verify(layoutService, never()).save(eq(window.getState()), any(Portlet.class));

    Portlet stored = new Portlet();
    stored.setValue("groupIds", "[{\"groupId\":\"/platform/x\"}]");
    stored.setValue("headerTranslations", "{\"en\":\"Team\"}");
    when(layoutService.load(window.getState())).thenReturn(stored);
    siteLayoutService.updateSiteApplicationPreferences(SITE_KEY,
                                                       31,
                                                       List.of(new PortletInstancePreference("pageSize", "20")),
                                                       TEST_USER,
                                                       false);
    verify(layoutService).save(eq(window.getState()),
                               argThat(prefs -> "20".equals(prefs.getValue("pageSize"))
                                                && "[{\"groupId\":\"/platform/x\"}]".equals(prefs.getValue("groupIds"))
                                                && prefs.getPreference("headerTranslations") == null));
  }

  private Container nested(ModelObject child) {
    Container container = new Container();
    container.setChildren(new ArrayList<>(List.of(child)));
    return container;
  }

  private void assertSitePublishRefused(SiteLayout submittedLayout) {
    PortalConfig storedSite = layoutService.getPortalConfig(SITE_KEY);
    Container storedLayout = storedSite.getPortalLayout();
    PortalConfig submittedSite = submittedSite(submittedLayout);

    IllegalStateException exception = assertThrows(IllegalStateException.class, () -> publish(submittedSite));
    assertEquals("layout.siteOutdatedError", exception.getMessage());
    assertSame(storedLayout, storedSite.getPortalLayout());
    // Nothing is read for a copy, nor written, nor announced
    verify(layoutService, never()).load(any(ApplicationState.class));
    verify(layoutService, never()).save(any(PortalConfig.class));
    verify(listenerService, never()).broadcast(any(String.class), any(), any());
  }

  /**
   * Publishes as the layout REST does, the window states being resolved
   * through the container: a window another site holds would be read there
   * and copied, with the preferences the stub gives it.
   */
  private void publish(PortalConfig submittedSite) throws IllegalAccessException, ObjectNotFoundException {
    Portlet foreignPreferences = new Portlet();
    foreignPreferences.setValue("secret", "foreign value");
    when(layoutService.load(any(ApplicationState.class))).thenReturn(foreignPreferences);
    when(layoutService.getId(any(ApplicationState.class))).thenReturn("app/Portlet");
    try (MockedStatic<ExoContainerContext> exoContainerContext = mockStatic(ExoContainerContext.class)) {
      exoContainerContext.when(() -> ExoContainerContext.getService(LayoutService.class)).thenReturn(layoutService);
      siteLayoutService.updateSiteLayout(SITE_KEY, submittedSite, true, TEST_USER);
    }
  }

  /**
   * @return the layout the site layout editor publishes, which its draft site
   *         holds, its elements stored under ids the live site does not hold
   */
  private static SiteLayout publishedLayout() {
    return siteLayout("300",
                      container("301", container("302", window("400"), newWindow())),
                      container("303", container("304", new PageBody("305"))));
  }

  /**
   * @return the draft site the editor creates for the given user, holding the
   *         given layout, which the tested user may edit or not
   */
  private PortalConfig draftSite(String owner, boolean editable, SiteLayout layout) {
    SiteKey draftSiteKey = new SiteKey(PortalConfig.DRAFT, "portal_test_draft_" + owner);
    PortalConfig draftSite = new PortalConfig(draftSiteKey.getTypeName(), draftSiteKey.getName());
    draftSite.setPortalLayout(layout);
    when(layoutService.getPortalConfig(draftSiteKey)).thenReturn(draftSite);
    when(aclService.canEditSite(draftSite, TEST_USER)).thenReturn(editable);
    return draftSite;
  }

  private void assertSiteDraftRefused(SiteLayout submittedLayout) {
    assertSiteDraftRefused(storedSite(), submittedLayout);
  }

  private void assertSiteDraftRefused(PortalConfig storedSite, SiteLayout submittedLayout) {
    Container storedLayout = storedSite.getPortalLayout();
    PortalConfig submittedSite = submittedSite(submittedLayout);

    IllegalStateException exception = assertThrows(IllegalStateException.class,
                                                   () -> siteLayoutService.updateSiteLayout(SITE_KEY,
                                                                                            submittedSite,
                                                                                            false,
                                                                                            TEST_USER));
    assertEquals("layout.siteOutdatedError", exception.getMessage());
    assertSame(storedLayout, storedSite.getPortalLayout());
    verify(layoutService, never()).save(any(PortalConfig.class));
  }

  /**
   * @return the stored site the tests edit, its layout rooted at the container
   *         100, holding the containers 101 to 104, the body placeholder 105
   *         and the window 200
   */
  private PortalConfig storedSite() {
    PortalConfig storedSite = new PortalConfig(SITE_KEY.getTypeName(), SITE_KEY.getName());
    storedSite.setPortalLayout(siteLayout("100",
                                          container("101", container("102", window("200"))),
                                          container("103", container("104", new PageBody("105")))));
    when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(storedSite);
    when(aclService.canEditSite(SITE_KEY, TEST_USER)).thenReturn(true);
    return storedSite;
  }

  private PortalConfig submittedSite(SiteLayout submittedLayout) {
    PortalConfig submittedSite = mock(PortalConfig.class);
    when(submittedSite.getPortalLayout()).thenReturn(submittedLayout);
    return submittedSite;
  }

  /**
   * @return the layout the site layout editor sends when it arranges a site into
   *         sidebars, banners and a middle holding the page body, the given
   *         applications in its left sidebar: each container is new but the root
   */
  private static SiteLayout arrangedLayout(String rootStorageId, ModelObject... applications) {
    SiteLayout layout = siteLayout(rootStorageId,
                                   templated(null, "Sidebar", templated(null, "SidebarCell", applications)),
                                   templated(null,
                                             "SiteMiddleBody",
                                             templated(null,
                                                       "Banner",
                                                       templated(null, "BannerCell"),
                                                       templated(null, "BannerCell"),
                                                       templated(null, "BannerCell")),
                                             templated(null,
                                                       "SiteMiddleCenterBody",
                                                       templated(null, "Sidebar", templated(null, "SidebarCell")),
                                                       new PageBody(),
                                                       templated(null, "Sidebar", templated(null, "SidebarCell"))),
                                             templated(null, "Banner", templated(null, "BannerCell"))),
                                   templated(null, "Sidebar", templated(null, "SidebarCell")));
    layout.setTemplate(SITE_LAYOUT);
    return layout;
  }

  private static SiteLayout siteLayout(String storageId, ModelObject... children) {
    SiteLayout siteLayout = new SiteLayout();
    siteLayout.setStorageId(storageId);
    siteLayout.setChildren(new ArrayList<>(Arrays.asList(children)));
    return siteLayout;
  }

  private static Container container(String storageId, ModelObject... children) {
    Container container = new Container(storageId);
    container.setChildren(new ArrayList<>(Arrays.asList(children)));
    return container;
  }

  /**
   * @return a window as the layout REST builds it, its state id being its
   *         storage id
   */
  private static Application window(String storageId) {
    return window(storageId, storageId);
  }

  private static Application window(String storageId, String stateId) {
    Application application = new Application(storageId);
    application.setState(new PersistentApplicationState(stateId));
    return application;
  }

  private static Application newWindow() {
    Application application = new Application((String) null);
    application.setState(new TransientApplicationState("app/portlet"));
    return application;
  }

  private PortalConfig storedSiteProperties() {
    PortalConfig stored = new PortalConfig(SITE_KEY.getTypeName(), SITE_KEY.getName(), "portal_3");
    stored.setLabel("Old");
    stored.setDescription("Old description");
    stored.setIcon("fa-old");
    stored.setDisplayed(true);
    stored.setDisplayOrder(3);
    stored.setAccessPermissions(new String[] { "*:/platform/users" });
    stored.setEditPermission("*:/platform/administrators");
    return stored;
  }

  private void defaultLocale(Locale locale) {
    LocaleConfig localeConfig = mock(LocaleConfig.class);
    when(localeConfig.getLocale()).thenReturn(locale);
    when(localeConfigService.getDefaultLocaleConfig()).thenReturn(localeConfig);
  }

}

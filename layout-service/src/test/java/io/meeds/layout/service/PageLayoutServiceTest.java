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
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.Objects;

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

import org.exoplatform.commons.addons.AddOnService;
import org.exoplatform.commons.exception.ObjectNotFoundException;
import org.exoplatform.container.ExoContainerContext;
import org.exoplatform.portal.config.UserACL;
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
import org.exoplatform.portal.mop.PageType;
import org.exoplatform.portal.mop.QueryResult;
import org.exoplatform.portal.mop.SiteKey;
import org.exoplatform.portal.mop.importer.ImportMode;
import org.exoplatform.portal.mop.page.PageContext;
import org.exoplatform.portal.mop.page.PageKey;
import org.exoplatform.portal.mop.page.PageState;
import org.exoplatform.portal.mop.service.LayoutService;
import org.exoplatform.portal.pom.spi.portlet.Portlet;
import org.exoplatform.services.listener.ListenerService;

import io.meeds.layout.model.PageCreateModel;
import io.meeds.layout.model.PageTemplate;
import io.meeds.layout.model.PermissionUpdateModel;
import io.meeds.layout.model.PortletInstanceContext;
import io.meeds.layout.model.PortletInstancePreference;
import io.meeds.layout.util.LayoutPermissionValidator;

import lombok.SneakyThrows;

@SpringBootTest(classes = { PageLayoutService.class })
@ExtendWith(MockitoExtension.class)
public class PageLayoutServiceTest {

  private static final String     ADDON_CONTAINER      = "addonContainer";

  private static final String     TEST_ADDON_CONTAINER = "testAddonContainer";

  private static final String     TEST_USER            = "testuser";

  private static final SiteKey    SITE_KEY             = SiteKey.portal("test");

  private static final String     GUESTS_GROUP         = "/platform/guests";

  private static final List<String> REFUSED_PERMISSIONS  = List.of("Everyone",
                                                                   "*:Everyone",
                                                                   "manager:Everyone",
                                                                   GUESTS_GROUP,
                                                                   "*:" + GUESTS_GROUP);

  private static final PageKey    PAGE_KEY             = PageKey.parse("portal::test::test");

  private static final List<String> ACCEPTED_LINKS       = List.of("https://meeds.io",
                                                                   "HTTP://meeds.io/a?b=c#d",
                                                                   "/portal/dw/home",
                                                                   "/portal/dw/home#anchor",
                                                                   "/",
                                                                   "mailto:contact@meeds.io",
                                                                   "MAILTO:contact@meeds.io",
                                                                   "mailto:contact@meeds.io?subject=Hello%20World",
                                                                   "tel:+33123456789",
                                                                   "Tel:+33123456789");

  private static final List<String> REFUSED_LINKS        = Arrays.asList("javascript:alert(1)",
                                                                   "JavaScript:alert(document.domain)",
                                                                   "javascript://x%0aalert(1)",
                                                                   " javascript:alert(1)",
                                                                   "java\tscript:alert(1)",
                                                                   "vbscript:msgbox(1)",
                                                                   "data:text/html,x",
                                                                   "data:text/html;base64,PHNjcmlwdD4=",
                                                                   "JAVASCRIPT:alert(1)",
                                                                   "\tjavascript:alert(1)",
                                                                   "\njavascript:alert(1)",
                                                                   "\u0001javascript:alert(1)",
                                                                   "javascript:alert(1)//mailto:a@b.c",
                                                                   "tel:+33\njavascript:alert(1)",
                                                                   " mailto:contact@meeds.io",
                                                                   "\ttel:+33123456789",
                                                                   "mailto:contact@meeds.io\n",
                                                                   "mailto:contact@meeds.io and more",
                                                                   "mailto:<x>",
                                                                   "mailto:",
                                                                   "tel:",
                                                                   "mailto",
                                                                   "sms:+33123456789",
                                                                   "ftp://meeds.io/x",
                                                                   "tel:+33" + "1".repeat(2048),
                                                                   "www.meeds.io",
                                                                   "#link",
                                                                   "//evil.example/x",
                                                                   "/\\evil.example/x",
                                                                   "https://meeds.io/a\"b",
                                                                   "https://meeds.io/<x>",
                                                                   "/" + "a".repeat(2048),
                                                                   "",
                                                                   null);

  private static final List<String> KEPT_TEMPLATES     = Arrays.asList(SITE_LAYOUT,
                                                                       PAGE_LAYOUT,
                                                                       CONTAINER,
                                                                       "FlexContainer",
                                                                       "GridContainer",
                                                                       "CellContainer",
                                                                       "Sidebar",
                                                                       "SidebarCell",
                                                                       "Banner",
                                                                       "BannerCell",
                                                                       "SiteMiddleBody",
                                                                       "SiteMiddleCenterBody",
                                                                       "nop",
                                                                       "Container",
                                                                       "Banni\u00e8re",
                                                                       "",
                                                                       "  ",
                                                                       null);

  private static final List<String> REPLACED_TEMPLATES = List.of(OTHER_TEMPLATE,
                                                                 "system:/groovy/other/Other.gtmpl",
                                                                 "system:/groovy/portal/webui/container/UIAddOnContainer.gtmpl",
                                                                 "war:/groovy/portal/webui/container/UIContainer.gtmpl",
                                                                 "groovy/portal/webui/container/UIContainer.gtmpl",
                                                                 CONTAINER + " ",
                                                                 "UIContainer.gtmpl",
                                                                 "Other-Container",
                                                                 "Other Container",
                                                                 "Container1",
                                                                 "FlexContainer ",
                                                                 "FlexContainer\n");

  @MockitoBean
  private LayoutService           layoutService;

  @MockitoBean
  private LayoutAclService        aclService;

  @MockitoBean
  private PageTemplateService     pageTemplateService;

  @MockitoBean
  private UserPortalConfigService userPortalConfigService;

  @MockitoBean
  private AddOnService            addOnService;

  @MockitoBean
  private ContainerLayoutService  containerLayoutService;

  @MockitoBean
  private PortletInstanceService  portletInstanceService;

  @MockitoBean
  private ListenerService         listenerService;

  @MockitoBean
  private PortletService          portletService;

  @Autowired
  private PageLayoutService       pageLayoutService;

  @Mock
  private PortalConfig            portalConfig;

  @Mock
  private PageContext             pageContext;

  @Mock
  private PageState               pageState;

  @Mock
  private Page                    page;

  @Mock
  private PortalConfig            site;

  @Test
  @SuppressWarnings("unchecked")
  public void getPages() {
    String siteTypeName = SITE_KEY.getTypeName();
    String siteName = SITE_KEY.getName();
    String pageDisplayName = "pageDisplayName";
    int offset = 0;
    int limit = 10;

    List<PageContext> pageContexts = new ArrayList<>();
    QueryResult<PageContext> queryResult = mock(QueryResult.class);
    when(queryResult.iterator()).thenAnswer(invocation -> pageContexts.iterator());
    when(layoutService.findPages(offset,
                                 limit,
                                 SITE_KEY.getType(),
                                 siteName,
                                 null,
                                 pageDisplayName)).thenReturn(queryResult);
    List<PageContext> result = pageLayoutService.getPages(siteTypeName, siteName, pageDisplayName, offset, limit, TEST_USER);
    assertNotNull(result);
    assertEquals(0, result.size());

    when(pageContext.getKey()).thenReturn(PAGE_KEY);
    pageContexts.add(pageContext);
    result = pageLayoutService.getPages(siteTypeName, siteName, pageDisplayName, offset, limit, TEST_USER);
    assertNotNull(result);
    assertEquals(0, result.size());

    when(aclService.canViewPage(PAGE_KEY, TEST_USER)).thenReturn(true);
    result = pageLayoutService.getPages(siteTypeName, siteName, pageDisplayName, offset, limit, TEST_USER);
    assertNotNull(result);
    assertEquals(1, result.size());
  }

  @Test
  @SneakyThrows
  public void impersonateSite() {
    SiteLayout pageBodyContainer = mock(SiteLayout.class);
    when(site.getPortalLayout()).thenReturn(pageBodyContainer);
    when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(site);
    assertDoesNotThrow(() -> pageLayoutService.impersonateSite(SITE_KEY));

    when(layoutService.findPages(SITE_KEY)).thenReturn(Collections.singletonList(pageContext));
    when(pageContext.getKey()).thenReturn(PAGE_KEY);
    when(layoutService.getPage(PAGE_KEY)).thenReturn(page);
    Container container = mock(Container.class);
    Application application = mock(Application.class);
    Portlet preferences = mock(Portlet.class);
    when(container.getChildren()).thenReturn(new ArrayList<>(Collections.singleton(application)));
    when(page.getChildren()).thenReturn(new ArrayList<>(Collections.singleton(container)));
    when(portletInstanceService.getApplicationPortletPreferences(application)).thenReturn(preferences);
    ApplicationState state = mock(ApplicationState.class);
    when(application.getState()).thenReturn(state);

    pageLayoutService.impersonateSite(SITE_KEY);

    verify(containerLayoutService).impersonateContainer(container, page);
    verify(layoutService, never()).save(state, preferences);

    when(application.getStorageId()).thenReturn("2");
    pageLayoutService.impersonateSite(SITE_KEY);
    verify(layoutService).save(state, preferences);
  }

  /**
   * A duplicated site's windows keep their own settings: their preferences are
   * generated with the copy marker, on the site layout as on every page; a
   * site made from a template gets them without it.
   */
  @Test
  @SneakyThrows
  public void impersonateSiteAsACopyPassesTheCopyMarkerToEveryWindow() {
    Application siteApplication = mock(Application.class);
    SiteLayout siteLayout = mock(SiteLayout.class);
    when(siteLayout.getChildren()).thenReturn(new ArrayList<>(Collections.singleton(siteApplication)));
    when(site.getPortalLayout()).thenReturn(siteLayout);
    when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(site);
    when(layoutService.findPages(SITE_KEY)).thenReturn(Collections.singletonList(pageContext));
    when(pageContext.getKey()).thenReturn(PAGE_KEY);
    when(layoutService.getPage(PAGE_KEY)).thenReturn(page);
    Container container = mock(Container.class);
    Application pageApplication = mock(Application.class);
    when(container.getChildren()).thenReturn(new ArrayList<>(Collections.singleton(pageApplication)));
    when(page.getChildren()).thenReturn(new ArrayList<>(Collections.singleton(container)));
    ArgumentCaptor<PortletInstanceContext> context = ArgumentCaptor.forClass(PortletInstanceContext.class);

    pageLayoutService.impersonateSite(SITE_KEY, true);

    verify(portletInstanceService).getApplicationPortletPreferences(eq(siteApplication), context.capture());
    verify(portletInstanceService).getApplicationPortletPreferences(eq(pageApplication), context.capture());
    context.getAllValues()
           .forEach(c -> assertEquals("true", c.getProperties().get(PortletInstanceContext.COPY_PROPERTY)));
    verify(portletInstanceService, never()).getApplicationPortletPreferences(any(Application.class));

    pageLayoutService.impersonateSite(SITE_KEY, false);

    verify(portletInstanceService).getApplicationPortletPreferences(siteApplication);
    verify(portletInstanceService).getApplicationPortletPreferences(pageApplication);
  }

  @Test
  public void getPage() throws IllegalAccessException, ObjectNotFoundException {
    assertThrows(ObjectNotFoundException.class, () -> pageLayoutService.getPage(PAGE_KEY, TEST_USER));
    when(layoutService.getPageContext(PAGE_KEY)).thenReturn(pageContext);
    assertThrows(IllegalAccessException.class, () -> pageLayoutService.getPage(PAGE_KEY, TEST_USER));
    when(aclService.canViewPage(PAGE_KEY, TEST_USER)).thenReturn(true);
    assertEquals(pageContext, pageLayoutService.getPage(PAGE_KEY, TEST_USER));
  }

  @Test
  public void getPageLayout() throws IllegalAccessException, ObjectNotFoundException {
    assertThrows(ObjectNotFoundException.class, () -> pageLayoutService.getPageLayout(PAGE_KEY, TEST_USER));
    when(layoutService.getPage(PAGE_KEY)).thenReturn(page);
    assertThrows(IllegalAccessException.class, () -> pageLayoutService.getPageLayout(PAGE_KEY, TEST_USER));
    when(aclService.canViewPage(PAGE_KEY, TEST_USER)).thenReturn(true);
    assertThrows(IllegalAccessException.class, () -> pageLayoutService.getPageLayout(PAGE_KEY, TEST_USER));
    when(aclService.canViewSite(PAGE_KEY.getSite(), TEST_USER)).thenReturn(true);
    assertNull(pageLayoutService.getPageLayout(PAGE_KEY, TEST_USER));
    when(aclService.hasAccessPermission(page, TEST_USER)).thenReturn(true);
    assertEquals(page, pageLayoutService.getPageLayout(PAGE_KEY, TEST_USER));
  }

  @Test
  public void getPageLayoutWithSite() throws IllegalAccessException, ObjectNotFoundException {
    when(layoutService.getPage(PAGE_KEY)).thenReturn(page);
    when(aclService.canViewPage(PAGE_KEY, TEST_USER)).thenReturn(true);
    when(aclService.canViewSite(PAGE_KEY.getSite(), TEST_USER)).thenReturn(true);
    when(aclService.hasAccessPermission(page, TEST_USER)).thenReturn(true);
    assertEquals(page, pageLayoutService.getPageLayout(PAGE_KEY, TEST_USER));

    assertThrows(ObjectNotFoundException.class, () -> pageLayoutService.getPageLayout(PAGE_KEY, 2l, TEST_USER));
    when(layoutService.getPortalConfig(2l)).thenReturn(site);
    when(site.getType()).thenReturn(SITE_KEY.getTypeName());
    when(site.getName()).thenReturn("wrapping");
    assertThrows(ObjectNotFoundException.class, () -> pageLayoutService.getPageLayout(PAGE_KEY, 2l, TEST_USER));
    when(aclService.canViewSite(SiteKey.portal("wrapping"), TEST_USER)).thenReturn(true);
    assertNull(pageLayoutService.getPageLayout(PAGE_KEY, 2l, TEST_USER));

    Container container = mock(Container.class);
    Application application = mock(Application.class);
    Portlet preferences = mock(Portlet.class);
    when(container.getChildren()).thenReturn(new ArrayList<>(Collections.singleton(application)));
    when(portletInstanceService.getApplicationPortletPreferences(application)).thenReturn(preferences);

    PageBody pageBody = mock(PageBody.class);
    SiteLayout pageBodyContainer = mock(SiteLayout.class);
    when(site.getPortalLayout()).thenReturn(pageBodyContainer);
    when(pageBodyContainer.getChildren()).thenReturn(new ArrayList<>(Collections.singleton(pageBody)));

    assertNull(pageLayoutService.getPageLayout(PAGE_KEY, 2l, TEST_USER));

    when(aclService.hasAccessPermission(any(), eq(TEST_USER))).thenReturn(true);

    ModelObject pageLayout = pageLayoutService.getPageLayout(PAGE_KEY, 2l, true, TEST_USER);
    assertNotNull(pageLayout);

    when(page.getChildren()).thenReturn(new ArrayList<>(Collections.singleton(container)));
    pageLayout = pageLayoutService.getPageLayout(PAGE_KEY, 2l, true, TEST_USER);
    assertNotNull(pageLayout);
    verify(application).setState(argThat(state -> state instanceof TransientApplicationState transientState
                                                  && Objects.equals(transientState.getContentState(), preferences)));
  }

  @Test
  public void getPageApplicationLayout() throws IllegalAccessException, ObjectNotFoundException {
    assertThrows(ObjectNotFoundException.class, () -> pageLayoutService.getPageApplicationLayout(PAGE_KEY, 2l, TEST_USER));
    // The page is read again at each call, as the storage does: the read leaves out what the user isn't admitted to
    when(layoutService.getPage(PAGE_KEY)).thenAnswer(invocation -> newPageWithWindow("2"));
    assertThrows(IllegalAccessException.class, () -> pageLayoutService.getPageApplicationLayout(PAGE_KEY, 2l, TEST_USER));
    when(aclService.canViewPage(PAGE_KEY, TEST_USER)).thenReturn(true);
    when(aclService.canViewSite(PAGE_KEY.getSite(), TEST_USER)).thenReturn(true);
    assertThrows(ObjectNotFoundException.class, () -> pageLayoutService.getPageApplicationLayout(PAGE_KEY, 2l, TEST_USER));
    when(aclService.hasAccessPermission(any(Page.class), eq(TEST_USER))).thenReturn(true);
    assertThrows(ObjectNotFoundException.class, () -> pageLayoutService.getPageApplicationLayout(PAGE_KEY, 2l, TEST_USER));
    when(aclService.hasAccessPermission(any(Container.class), eq(TEST_USER))).thenReturn(true);
    assertThrows(ObjectNotFoundException.class, () -> pageLayoutService.getPageApplicationLayout(PAGE_KEY, 2l, TEST_USER));
    assertThrows(ObjectNotFoundException.class, () -> pageLayoutService.getPageApplicationLayout(PAGE_KEY, 3l, TEST_USER));

    when(portletInstanceService.getAccessibleApplication(any(Application.class),
                                                         eq(TEST_USER))).thenAnswer(invocation -> invocation.getArgument(0));
    assertThrows(ObjectNotFoundException.class, () -> pageLayoutService.getPageApplicationLayout(PAGE_KEY, 3l, TEST_USER));
    Application application = pageLayoutService.getPageApplicationLayout(PAGE_KEY, 2l, TEST_USER);
    assertEquals("2", application.getStorageId());
    verify(portletInstanceService).expandPortletPreferences(application, null);
  }

  @Test
  public void getPageLayoutWithDynamicContainer() {
    when(layoutService.getPage(PAGE_KEY)).thenReturn(page);
    Container dynamicContainer = mock(Container.class);
    when(dynamicContainer.getFactoryId()).thenReturn(ADDON_CONTAINER);
    when(dynamicContainer.getName()).thenReturn(TEST_ADDON_CONTAINER);
    when(page.getChildren()).thenReturn(new ArrayList<>(Collections.singleton(dynamicContainer)));
    Application application = mock(Application.class);
    when(addOnService.getApplications(TEST_ADDON_CONTAINER)).thenReturn(Collections.singletonList(application));
    pageLayoutService.getPageLayout(PAGE_KEY);
    verify(dynamicContainer).setChildren(argThat(children -> children != null && children.size() == 1
                                                             && children.get(0) == application));
  }

  @Test
  @SneakyThrows
  public void createPage() {
    PageCreateModel pageModel = mock(PageCreateModel.class);
    when(pageModel.getPageSiteType()).thenReturn(SITE_KEY.getTypeName());
    when(pageModel.getPageSiteName()).thenReturn(SITE_KEY.getName());
    assertThrows(ObjectNotFoundException.class, () -> pageLayoutService.createPage(pageModel, TEST_USER));

    when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(portalConfig);
    assertThrows(IllegalAccessException.class, () -> pageLayoutService.createPage(pageModel, TEST_USER));

    when(aclService.canEditNavigation(SITE_KEY, TEST_USER)).thenReturn(true);
    when(pageModel.getPageName()).thenReturn(PAGE_KEY.getName());
    when(pageModel.getPageTemplateId()).thenReturn(2l);
    String pageTitle = "pageTitle";
    when(pageModel.getPageTitle()).thenReturn(pageTitle);

    String sitePermission = "site permission";
    when(portalConfig.getAccessPermissions()).thenReturn(new String[] { sitePermission });
    String siteEditPermission = "site edit permission";
    when(portalConfig.getEditPermission()).thenReturn(siteEditPermission);
    assertThrows(ObjectNotFoundException.class, () -> pageLayoutService.createPage(pageModel, TEST_USER));

    PageTemplate pageTemplate = mock(PageTemplate.class);
    when(pageTemplate.getContent()).thenReturn("{}");
    when(pageTemplateService.getPageTemplate(2l)).thenReturn(pageTemplate);

    pageLayoutService.createPage(pageModel, TEST_USER);
    verify(layoutService).save(any(PageContext.class),
                               argThat(p -> p.getAccessPermissions()[0].equals(sitePermission)
                                            && p.getEditPermission().equals(siteEditPermission)
                                            && p.getTitle().equals(pageTitle)));
    verify(listenerService).broadcast(eq(PageLayoutService.PAGE_UPDATED_EVENT), eq(TEST_USER), any());

    String pagePermission = "page permission";
    when(pageModel.getAccessPermissions()).thenReturn(new String[] { pagePermission });
    String pageEditPermission = "page edit permission";
    when(pageModel.getEditPermission()).thenReturn(pageEditPermission);
    pageLayoutService.createPage(pageModel, TEST_USER);
    verify(layoutService).save(any(PageContext.class),
                               argThat(p -> p.getAccessPermissions()[0].equals(pagePermission)
                                            && p.getEditPermission().equals(pageEditPermission)));
  }

  @Test
  @SneakyThrows
  public void createPageWithLink() {
    PageCreateModel pageModel = mock(PageCreateModel.class);
    when(pageModel.getPageSiteType()).thenReturn(SITE_KEY.getTypeName());
    when(pageModel.getPageSiteName()).thenReturn(SITE_KEY.getName());
    when(pageModel.getPageType()).thenReturn(PageType.LINK.name());
    when(pageModel.getLink()).thenReturn("https://meeds.io/link");
    when(pageModel.getPageName()).thenReturn(PAGE_KEY.getName());

    String pageTitle = "pageTitle";
    when(pageModel.getPageTitle()).thenReturn(pageTitle);
    String sitePermission = "site permission";
    when(portalConfig.getAccessPermissions()).thenReturn(new String[] { sitePermission });
    String siteEditPermission = "site edit permission";
    when(portalConfig.getEditPermission()).thenReturn(siteEditPermission);
    when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(portalConfig);
    when(aclService.canEditNavigation(SITE_KEY, TEST_USER)).thenReturn(true);

    pageLayoutService.createPage(pageModel, TEST_USER);
    verify(layoutService).save(any(PageContext.class),
                               argThat(p -> p.getAccessPermissions()[0].equals(sitePermission)
                                            && p.getEditPermission().equals(siteEditPermission)
                                            && p.getLink().equals(pageModel.getLink())
                                            && p.getType().equals(PageType.LINK.name())
                                            && p.getTitle().equals(pageTitle)));
  }

  /**
   * A template names its windows by content and preferences: the storage ids it
   * carries are dropped, so the preferences of the stored windows they name,
   * which the container resolves from the window's state, are not copied.
   */
  @Test
  @SneakyThrows
  public void createPageFromTemplateCopiesNoStoredWindow() {
    PageCreateModel pageModel = mock(PageCreateModel.class);
    when(pageModel.getPageSiteType()).thenReturn(SITE_KEY.getTypeName());
    when(pageModel.getPageSiteName()).thenReturn(SITE_KEY.getName());
    when(pageModel.getPageName()).thenReturn(PAGE_KEY.getName());
    when(pageModel.getPageTemplateId()).thenReturn(2l);
    when(portalConfig.getAccessPermissions()).thenReturn(new String[] { "site permission" });
    when(portalConfig.getEditPermission()).thenReturn("site edit permission");
    when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(portalConfig);
    when(aclService.canEditNavigation(SITE_KEY, TEST_USER)).thenReturn(true);
    PageTemplate pageTemplate = mock(PageTemplate.class);
    when(pageTemplate.getContent()).thenReturn("""
        {"children":[{"template":"system:/groovy/portal/webui/container/UIContainer.gtmpl","children":[
          {"storageId":"500","contentId":"app/TemplatePortlet","preferences":[{"name":"own","value":"template value"}]},
          {"storageId":"501"},
          {"contentId":"app/OtherPortlet"}]}]}
        """);
    when(pageTemplateService.getPageTemplate(2l)).thenReturn(pageTemplate);
    Portlet foreignPreferences = new Portlet();
    foreignPreferences.setValue("secret", "foreign value");
    when(layoutService.load(any(ApplicationState.class))).thenReturn(foreignPreferences);
    when(layoutService.getId(any(ApplicationState.class))).thenReturn("foreign/Portlet");

    // The window state is resolved through the container
    try (MockedStatic<ExoContainerContext> exoContainerContext = mockStatic(ExoContainerContext.class)) {
      exoContainerContext.when(() -> ExoContainerContext.getService(LayoutService.class)).thenReturn(layoutService);
      pageLayoutService.createPage(pageModel, TEST_USER);
    }

    ArgumentCaptor<Page> savedPage = ArgumentCaptor.forClass(Page.class);
    verify(layoutService).save(any(PageContext.class), savedPage.capture());
    List<Application> windows = new ArrayList<>();
    collectWindows(savedPage.getValue(), windows);
    assertEquals(2, windows.size());
    windows.forEach(window -> assertNull(window.getStorageId()));
    TransientApplicationState templateWindow = (TransientApplicationState) windows.get(0).getState();
    assertEquals("app/TemplatePortlet", templateWindow.getContentId());
    assertEquals("template value", templateWindow.getContentState().getValue("own"));
    assertNull(templateWindow.getContentState().getValue("secret"));
    assertEquals("app/OtherPortlet", ((TransientApplicationState) windows.get(1).getState()).getContentId());
    verify(layoutService, never()).load(any(ApplicationState.class));
  }

  @Test
  @SneakyThrows
  public void createPageWithAcceptedLinks() {
    when(portalConfig.getAccessPermissions()).thenReturn(new String[] { "site permission" });
    when(portalConfig.getEditPermission()).thenReturn("site edit permission");
    when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(portalConfig);
    when(aclService.canEditNavigation(SITE_KEY, TEST_USER)).thenReturn(true);
    for (String link : ACCEPTED_LINKS) {
      pageLayoutService.createPage(linkPageModel(link), TEST_USER);
      verify(layoutService).save(any(PageContext.class), argThat(p -> link.equals(p.getLink())));
    }
  }

  @Test
  @SneakyThrows
  public void createPageWithRefusedLinkIsRefusedBeforeAnythingIsSaved() {
    when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(portalConfig);
    when(aclService.canEditNavigation(SITE_KEY, TEST_USER)).thenReturn(true);
    for (String link : REFUSED_LINKS) {
      PageCreateModel pageModel = linkPageModel(link);
      IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                                                      () -> pageLayoutService.createPage(pageModel, TEST_USER),
                                                      String.valueOf(link));
      assertEquals(PageLayoutService.LINK_NOT_ACCEPTED, refusal.getMessage(), String.valueOf(link));
    }
    verify(layoutService, never()).save(any(PageContext.class), any(Page.class));
    verify(listenerService, never()).broadcast(eq(PageLayoutService.PAGE_UPDATED_EVENT), any(), any());
  }

  @Test
  public void clonePage() throws IllegalAccessException, ObjectNotFoundException {
    assertThrows(ObjectNotFoundException.class, () -> pageLayoutService.clonePage(PAGE_KEY, TEST_USER));
    when(layoutService.getPage(PAGE_KEY)).thenReturn(page);
    assertThrows(IllegalAccessException.class, () -> pageLayoutService.clonePage(PAGE_KEY, TEST_USER));
    when(aclService.canEditPage(PAGE_KEY, TEST_USER)).thenReturn(true);

    pageLayoutService.clonePage(PAGE_KEY, TEST_USER);
    verify(page).resetStorage();
    verify(page).setName(PAGE_KEY.getName() + "_draft_" + TEST_USER);
    verify(page).setAccessPermissions(null);
    verify(page, never()).setEditPermission(any());
    verify(layoutService).save(any(PageContext.class), eq(page));
  }

  @Test
  public void clonePageWithDynamicContainer() throws IllegalAccessException, ObjectNotFoundException {
    when(layoutService.getPage(PAGE_KEY)).thenReturn(page);
    Container dynamicContainer = mock(Container.class);
    when(dynamicContainer.getFactoryId()).thenReturn(ADDON_CONTAINER);
    when(dynamicContainer.getName()).thenReturn(TEST_ADDON_CONTAINER);
    when(page.getChildren()).thenReturn(new ArrayList<>(Collections.singleton(dynamicContainer)));
    Application application = mock(Application.class);
    when(addOnService.getApplications(TEST_ADDON_CONTAINER)).thenReturn(Collections.singletonList(application));
    when(aclService.canEditPage(PAGE_KEY, TEST_USER)).thenReturn(true);

    pageLayoutService.clonePage(PAGE_KEY, TEST_USER);
    verify(page).setChildren(argThat(children -> children != null && children.size() == 1 && children.get(0) == application));
  }

  @Test
  public void updatePageApplicationPreferences() throws IllegalAccessException, ObjectNotFoundException {
    PortletInstancePreference portletInstancePreference = mock(PortletInstancePreference.class);
    List<PortletInstancePreference> preferences = Collections.singletonList(portletInstancePreference);
    assertThrows(ObjectNotFoundException.class,
                 () -> pageLayoutService.updatePageApplicationPreferences(PAGE_KEY, 2l, preferences, TEST_USER));
    when(layoutService.getPage(PAGE_KEY)).thenReturn(page);
    assertThrows(IllegalAccessException.class,
                 () -> pageLayoutService.updatePageApplicationPreferences(PAGE_KEY, 2l, preferences, TEST_USER));
    when(aclService.canEditPage(PAGE_KEY, TEST_USER)).thenReturn(true);
    assertThrows(ObjectNotFoundException.class,
                 () -> pageLayoutService.updatePageApplicationPreferences(PAGE_KEY, 2l, preferences, TEST_USER));

    Container container = mock(Container.class);
    Application application = mock(Application.class);
    when(container.getChildren()).thenReturn(new ArrayList<>(Collections.singleton(application)));
    when(page.getChildren()).thenReturn(new ArrayList<>(Collections.singleton(container)));
    when(application.getStorageId()).thenReturn("2");
    ApplicationState state = mock(ApplicationState.class);
    when(application.getState()).thenReturn(state);
    when(portletInstancePreference.getName()).thenReturn("name");
    when(portletInstancePreference.getValue()).thenReturn("value");

    pageLayoutService.updatePageApplicationPreferences(PAGE_KEY, 2l, preferences, TEST_USER);
    verify(layoutService).save(eq(state), argThat(prefs -> prefs.getValue("name").equals("value")));
    verify(listenerService).broadcast(PageLayoutService.PAGE_UPDATED_EVENT, TEST_USER, PAGE_KEY.format());
  }

  @Test
  public void updatePageApplicationPreferencesRefusesAProtectedPreference() throws Exception {
    Application application = mockPageApplication();
    when(portletService.getProtectedPreferences("social/PeopleList")).thenReturn(Set.of("groupIds"));
    List<PortletInstancePreference> preferences = List.of(new PortletInstancePreference("pageSize", "20"),
                                                          new PortletInstancePreference("groupIds", "[\"/spaces/hidden\"]"));

    assertThrows(IllegalAccessException.class,
                 () -> pageLayoutService.updatePageApplicationPreferences(PAGE_KEY, 2l, preferences, TEST_USER, true));
    assertThrows(IllegalAccessException.class,
                 () -> pageLayoutService.updatePageApplicationPreferences(PAGE_KEY, 2l, preferences, TEST_USER, false));
    verify(layoutService, never()).save(eq(application.getState()), any(Portlet.class));
  }

  @Test
  public void updatePageApplicationPreferencesKeepsTheStoredProtectedPreferencesWhenReplacingTheOthers() throws Exception {
    Application application = mockPageApplication();
    when(portletService.getProtectedPreferences("social/PeopleList")).thenReturn(Set.of("groupIds"));
    Portlet stored = new Portlet();
    stored.setValue("groupIds", "[{\"groupId\":\"/platform/x\"}]");
    stored.setValue("headerTranslations", "{\"en\":\"Team\"}");
    when(layoutService.load(application.getState())).thenReturn(stored);

    pageLayoutService.updatePageApplicationPreferences(PAGE_KEY,
                                                       2l,
                                                       List.of(new PortletInstancePreference("pageSize", "20")),
                                                       TEST_USER,
                                                       false);

    verify(layoutService).save(eq(application.getState()),
                               argThat(prefs -> "20".equals(prefs.getValue("pageSize"))
                                                && "[{\"groupId\":\"/platform/x\"}]".equals(prefs.getValue("groupIds"))
                                                && prefs.getPreference("headerTranslations") == null));
  }

  @Test
  public void updatePageLayoutStripsTheProtectedPreferencesBeforeTheStorageReset() throws Exception {
    when(layoutService.getPage(PAGE_KEY)).thenReturn(page);
    when(aclService.canEditPage(PAGE_KEY, TEST_USER)).thenReturn(true);
    when(page.getPageKey()).thenReturn(PAGE_KEY);
    ArrayList<ModelObject> children = new ArrayList<>();
    when(page.getChildren()).thenReturn(children);

    pageLayoutService.updatePageLayout(PAGE_KEY.format(), page, true, TEST_USER);

    InOrder inOrder = inOrder(portletService, page, layoutService);
    inOrder.verify(portletService).stripProtectedPreferences(children);
    inOrder.verify(page).resetStorage();
    inOrder.verify(layoutService).save(page);
  }

  @Test
  public void cloneSectionCopiesTheWindowsAsACopyNotATemplate() throws Exception {
    Container section = new Container("5");
    Container parent = new Container("4");
    parent.setChildren(new ArrayList<>(List.of(section)));
    when(containerLayoutService.findContainer(PAGE_KEY, 5l)).thenReturn(section);
    when(aclService.canEditPage(PAGE_KEY, TEST_USER)).thenReturn(true);
    when(layoutService.getPage(PAGE_KEY)).thenReturn(page);
    when(page.getChildren()).thenReturn(new ArrayList<>(List.of(parent)));
    when(page.getPageKey()).thenReturn(PAGE_KEY);
    Container clone = new Container();
    when(containerLayoutService.cloneContainer(section, true)).thenReturn(clone);

    pageLayoutService.cloneSection(PAGE_KEY, 5l, TEST_USER);

    verify(containerLayoutService).cloneContainer(section, true);
    verify(containerLayoutService, never()).cloneContainer(section);
    assertEquals(clone, parent.getChildren().get(1));
  }

  private Application mockPageApplication() {
    when(layoutService.getPage(PAGE_KEY)).thenReturn(page);
    when(aclService.canEditPage(PAGE_KEY, TEST_USER)).thenReturn(true);
    Container container = mock(Container.class);
    Application application = mock(Application.class);
    when(container.getChildren()).thenReturn(new ArrayList<>(Collections.singleton(application)));
    when(page.getChildren()).thenReturn(new ArrayList<>(Collections.singleton(container)));
    when(application.getStorageId()).thenReturn("2");
    ApplicationState state = mock(ApplicationState.class);
    when(application.getState()).thenReturn(state);
    when(layoutService.getId(state)).thenReturn("social/PeopleList");
    return application;
  }

  @Test
  public void updatePageLayout() throws IllegalAccessException, ObjectNotFoundException {
    assertThrows(ObjectNotFoundException.class,
                 () -> pageLayoutService.updatePageLayout(PAGE_KEY.format(), page, true, TEST_USER));
    when(layoutService.getPage(PAGE_KEY)).thenReturn(page);
    assertThrows(IllegalAccessException.class,
                 () -> pageLayoutService.updatePageLayout(PAGE_KEY.format(), page, true, TEST_USER));
    when(aclService.canEditPage(PAGE_KEY, TEST_USER)).thenReturn(true);

    when(page.getPageKey()).thenReturn(PAGE_KEY);
    pageLayoutService.updatePageLayout(PAGE_KEY.format(), page, false, TEST_USER);
    verify(page, never()).resetStorage();
    verify(page).setChildren(any());
    verify(layoutService).save(page);
    verify(listenerService).broadcast(PageLayoutService.PAGE_UPDATED_EVENT, TEST_USER, PAGE_KEY.format());
    verify(listenerService, never()).broadcast(eq(PageLayoutService.PAGE_PUBLISHED_EVENT), any(), any());

    pageLayoutService.updatePageLayout(PAGE_KEY.format(), page, true, TEST_USER);
    verify(page).resetStorage();
    InOrder published = inOrder(layoutService, listenerService);
    published.verify(layoutService, times(2)).save(page);
    published.verify(listenerService).broadcast(PageLayoutService.PAGE_PUBLISHED_EVENT, TEST_USER, PAGE_KEY.format());

    String width = "36px";
    String height = "36%";
    String borderColor = "#256977";

    when(page.getWidth()).thenReturn(width);
    when(page.getHeight()).thenReturn(height);
    ModelStyle cssStyle = mock(ModelStyle.class);
    when(page.getCssStyle()).thenReturn(cssStyle);
    when(cssStyle.getBorderColor()).thenReturn(borderColor);
    assertDoesNotThrow(() -> pageLayoutService.updatePageLayout(PAGE_KEY.format(), page, true, TEST_USER));

    when(page.getWidth()).thenReturn("eval('alert(`XSS in width CSS style`)')");
    assertThrows(IllegalArgumentException.class,
                 () -> pageLayoutService.updatePageLayout(PAGE_KEY.format(), page, true, TEST_USER));
    when(page.getWidth()).thenReturn(width);

    when(page.getHeight()).thenReturn("eval('alert(`XSS in height CSS style`)')");
    assertThrows(IllegalArgumentException.class,
                 () -> pageLayoutService.updatePageLayout(PAGE_KEY.format(), page, true, TEST_USER));
    when(page.getHeight()).thenReturn(height);

    when(cssStyle.getBorderColor()).thenReturn("eval('alert(`XSS in background CSS style`)')");
    assertThrows(IllegalArgumentException.class,
                 () -> pageLayoutService.updatePageLayout(PAGE_KEY.format(), page, true, TEST_USER));
    when(cssStyle.getBorderColor()).thenReturn(borderColor);

    assertDoesNotThrow(() -> pageLayoutService.updatePageLayout(PAGE_KEY.format(), page, true, TEST_USER));

    Application application = mock(Application.class);
    when(page.getChildren()).thenReturn(new ArrayList<>(Collections.singletonList(application)));

    when(application.getWidth()).thenReturn("eval('alert(`XSS in application width CSS style`)')");
    assertThrows(IllegalArgumentException.class,
                 () -> pageLayoutService.updatePageLayout(PAGE_KEY.format(), page, true, TEST_USER));
    when(application.getWidth()).thenReturn(width);

    when(application.getHeight()).thenReturn("eval('alert(`XSS in application height CSS style`)')");
    assertThrows(IllegalArgumentException.class,
                 () -> pageLayoutService.updatePageLayout(PAGE_KEY.format(), page, true, TEST_USER));
    when(application.getHeight()).thenReturn(height);

    ModelStyle applicationCssStyle = mock(ModelStyle.class);
    when(application.getCssStyle()).thenReturn(applicationCssStyle);
    when(applicationCssStyle.getBorderColor()).thenReturn("eval('alert(`XSS in application background CSS style`)')");
    assertThrows(IllegalArgumentException.class,
                 () -> pageLayoutService.updatePageLayout(PAGE_KEY.format(), page, true, TEST_USER));
    when(applicationCssStyle.getBorderColor()).thenReturn(borderColor);

    assertDoesNotThrow(() -> pageLayoutService.updatePageLayout(PAGE_KEY.format(), page, true, TEST_USER));

    // The icon colour passes a hex-only check, stricter than the generic character class
    when(cssStyle.getIconColor()).thenReturn("rgb(1, 2, 3)");
    assertThrows(IllegalArgumentException.class,
                 () -> pageLayoutService.updatePageLayout(PAGE_KEY.format(), page, true, TEST_USER));
    when(cssStyle.getIconColor()).thenReturn("initial");
    assertThrows(IllegalArgumentException.class,
                 () -> pageLayoutService.updatePageLayout(PAGE_KEY.format(), page, true, TEST_USER));
    when(cssStyle.getIconColor()).thenReturn("#AABBCCDD");
    assertDoesNotThrow(() -> pageLayoutService.updatePageLayout(PAGE_KEY.format(), page, true, TEST_USER));

    when(applicationCssStyle.getIconColor()).thenReturn("#GGHHII");
    assertThrows(IllegalArgumentException.class,
                 () -> pageLayoutService.updatePageLayout(PAGE_KEY.format(), page, true, TEST_USER));
    when(applicationCssStyle.getIconColor()).thenReturn("#abc");
    assertDoesNotThrow(() -> pageLayoutService.updatePageLayout(PAGE_KEY.format(), page, true, TEST_USER));
  }

  @Test
  public void updatePageLayoutDraftKeepsHeldStorageIds() throws Exception {
    Page storedPage = storedPage();
    Page submittedPage = submittedPage(container("10",
                                                 container("11", window("20")),
                                                 container("12",
                                                           window("21"),
                                                           container("13", window("22"), newWindow()))),
                                       container(null, newWindow()),
                                       container("abc"),
                                       container("0"),
                                       container("-5"));

    pageLayoutService.updatePageLayout(PAGE_KEY.format(), submittedPage, false, TEST_USER);

    verify(submittedPage).checkStorage();
    assertSame(submittedPage.getChildren(), storedPage.getChildren());
    verify(layoutService).save(storedPage);
  }

  @Test
  public void updatePageLayoutDraftRefusesWindowNotHeldByPage() throws Exception {
    assertDraftRefused(container("10", container("11", window("20"), window("99"))));
  }

  @Test
  public void updatePageLayoutDraftRefusesContainerNotHeldByPage() throws Exception {
    assertDraftRefused(container("10", container("11", window("20"))), container("98"));
  }

  @Test
  public void updatePageLayoutDraftRefusesElementNotHeldByPageAtAnyDepth() throws Exception {
    assertDraftRefused(container("10", container("12", window("21"), container("13", window("22"), window("99")))));
  }

  /**
   * The state id is also another id than the storage id here:
   * {@link #updatePageLayoutDraftRefusesWindowStateWithoutStorageId()} pins the
   * state id check alone
   */
  @Test
  public void updatePageLayoutDraftRefusesWindowStateNotHeldByPage() throws Exception {
    assertDraftRefused(container("10", container("11", window("20", "99"))));
  }

  @Test
  public void updatePageLayoutDraftRefusesWindowStateWithoutStorageId() throws Exception {
    assertDraftRefused(container("10", container("11", window(null, "99"))));
  }

  /**
   * The storage id is also another id than the state id here:
   * {@link #updatePageLayoutDraftRefusesWindowNotHeldWithTransientState()} pins
   * the storage id check alone
   */
  @Test
  public void updatePageLayoutDraftRefusesWindowNotHeldWithHeldState() throws Exception {
    assertDraftRefused(container("10", container("11", window("99", "20"))));
  }

  @Test
  public void updatePageLayoutDraftRefusesWindowNotHeldWithTransientState() throws Exception {
    Application window = newWindow();
    window.setStorageId("99");
    assertDraftRefused(container("10", container("11", window)));
  }

  @Test
  public void updatePageLayoutDraftRefusesWindowWithStateOfAnotherHeldWindow() throws Exception {
    assertDraftRefused(container("10", container("11", window("20", "21"))));
  }

  @Test
  public void updatePageLayoutDraftRefusesHeldWindowIdOnContainer() throws Exception {
    assertDraftRefused(container("10", container("20")));
  }

  @Test
  public void updatePageLayoutDraftRefusesHeldContainerIdOnWindow() throws Exception {
    assertDraftRefused(container("10", container("11", window("12"))));
  }

  @Test
  public void updatePageLayoutDraftRefusesSignedStorageIdNotHeldByPage() throws Exception {
    assertDraftRefused(container("10", container("+98")));
  }

  @Test
  public void updatePageLayoutPublishesDraftElements() throws Exception {
    Page storedPage = storedPage();
    // The published layout is the draft's: its elements are stored under the
    // draft page the editor works on and are copied by the publication
    draftPage(TEST_USER, container("30", container("31", window("40"))));
    Page submittedPage = submittedPage(container("30", container("31", window("40"))));

    pageLayoutService.updatePageLayout(PAGE_KEY.format(), submittedPage, true, TEST_USER);

    verify(submittedPage).resetStorage();
    verify(submittedPage, never()).checkStorage();
    assertSame(submittedPage.getChildren(), storedPage.getChildren());
    verify(layoutService).save(storedPage);
  }

  @Test
  public void updatePageLayoutPublishesElementsHeldByPage() throws Exception {
    Page storedPage = storedPage();
    Page submittedPage = submittedPage(container("10",
                                                 container("11", window("20"), newWindow()),
                                                 container("12", window("21"), container("13", window("22")))),
                                       container(null, newWindow()));

    pageLayoutService.updatePageLayout(PAGE_KEY.format(), submittedPage, true, TEST_USER);

    verify(submittedPage).resetStorage();
    assertSame(submittedPage.getChildren(), storedPage.getChildren());
    verify(layoutService).save(storedPage);
    verify(listenerService).broadcast(PageLayoutService.PAGE_PUBLISHED_EVENT, TEST_USER, PAGE_KEY.format());
  }

  @Test
  public void updatePageLayoutPublishRefusesWindowHeldByNeitherPageNorDraft() throws Exception {
    storedPage();
    draftPage(TEST_USER, container("30", container("31", window("40"))));
    assertPublishRefused(container("30", container("31", window("40"), window("99"))));
  }

  @Test
  public void updatePageLayoutPublishRefusesWindowOfAnotherPage() throws Exception {
    storedPage();
    assertPublishRefused(container("10", container("11", window("20"), window("99"))));
  }

  @Test
  public void updatePageLayoutPublishRefusesWindowStateNotHeld() throws Exception {
    storedPage();
    assertPublishRefused(container("10", container("11", window("20", "99"))));
  }

  @Test
  public void updatePageLayoutPublishRefusesWindowStateWithoutStorageId() throws Exception {
    storedPage();
    assertPublishRefused(container("10", container("11", window(null, "99"))));
  }

  @Test
  public void updatePageLayoutPublishRefusesWindowNotHeldWithTransientState() throws Exception {
    storedPage();
    Application window = newWindow();
    window.setStorageId("99");
    assertPublishRefused(container("10", container("11", window)));
  }

  @Test
  public void updatePageLayoutPublishRefusesContainerNotHeld() throws Exception {
    storedPage();
    assertPublishRefused(container("10", container("11", window("20"))), container("98"));
  }

  @Test
  public void updatePageLayoutPublishRefusesDraftWindowsWhenUserCannotEditDraft() throws Exception {
    storedPage();
    draftPage(TEST_USER, false, container("30", container("31", window("40"))));
    assertPublishRefused(container("30", container("31", window("40"))));
  }

  @Test
  public void updatePageLayoutPublishRefusesWindowOfAnotherUsersDraft() throws Exception {
    storedPage();
    draftPage("otheruser", container("30", container("31", window("40"))));
    assertPublishRefused(container("30", container("31", window("40"))));
  }

  @Test
  public void updatePageLayoutDraftKeepsTheStoredTemplateOfAHeldContainer() throws Exception {
    Page storedPage = storedPage();
    storedPage.setChildren(new ArrayList<>(List.of(templated("10",
                                                             "GridContainer",
                                                             templated("11", STORED),
                                                             templated("12", "", templated("13", "CellContainer"))))));
    Page submittedPage = submittedPage(templated("10",
                                                 OTHER_TEMPLATE,
                                                 templated("11", "FlexContainer"),
                                                 templated("12", "Banner", templated("13", OTHER_TEMPLATE))));

    pageLayoutService.updatePageLayout(PAGE_KEY.format(), submittedPage, false, TEST_USER);

    assertEquals(List.of("GridContainer", STORED, "", "CellContainer"), templates(storedPage.getChildren()));
  }

  @Test
  public void updatePageLayoutDraftKeepsTheAcceptedTemplatesOfNewContainers() throws Exception {
    Page storedPage = storedPage();
    Page submittedPage = submittedPage(newContainers(KEPT_TEMPLATES));

    pageLayoutService.updatePageLayout(PAGE_KEY.format(), submittedPage, false, TEST_USER);

    assertEquals(KEPT_TEMPLATES, templates(storedPage.getChildren()));
  }

  @Test
  public void updatePageLayoutDraftSavesAnyOtherTemplateOfANewContainerAsThePlainContainer() throws Exception {
    Page storedPage = storedPage();
    Page submittedPage = submittedPage(newContainers(REPLACED_TEMPLATES));

    pageLayoutService.updatePageLayout(PAGE_KEY.format(), submittedPage, false, TEST_USER);

    assertEquals(Collections.nCopies(REPLACED_TEMPLATES.size(), CONTAINER), templates(storedPage.getChildren()));
  }

  @Test
  public void updatePageLayoutDraftSetsTheTemplateOfNewContainersAtAnyDepth() throws Exception {
    Page storedPage = storedPage();
    storedPage.setChildren(new ArrayList<>(List.of(templated("10", STORED))));
    Page submittedPage = submittedPage(templated("10",
                                                 "FlexContainer",
                                                 templated(null,
                                                           OTHER_TEMPLATE,
                                                           templated(null, "Sidebar", templated(null, OTHER_TEMPLATE))),
                                                 templated("abc", OTHER_TEMPLATE),
                                                 templated("0", OTHER_TEMPLATE),
                                                 templated("-5", OTHER_TEMPLATE)));

    pageLayoutService.updatePageLayout(PAGE_KEY.format(), submittedPage, false, TEST_USER);

    assertEquals(List.of(STORED, CONTAINER, "Sidebar", CONTAINER, CONTAINER, CONTAINER, CONTAINER),
                 templates(storedPage.getChildren()));
  }

  /**
   * The storage reset is the real one here: it clears the storage ids the stored
   * templates are found by
   */
  @Test
  public void updatePageLayoutPublicationKeepsTheStoredTemplates() throws Exception {
    Page storedPage = storedPage();
    storedPage.setChildren(new ArrayList<>(List.of(templated("10", "GridContainer"))));
    draftPage(TEST_USER, templated("30", "FlexContainer", templated("31", STORED)));
    Page submittedPage = new Page();
    submittedPage.setChildren(new ArrayList<>(List.of(templated("30",
                                                                OTHER_TEMPLATE,
                                                                templated("31", OTHER_TEMPLATE),
                                                                templated(null, OTHER_TEMPLATE)),
                                                      templated("10", OTHER_TEMPLATE))));

    pageLayoutService.updatePageLayout(PAGE_KEY.format(), submittedPage, true, TEST_USER);

    assertEquals(List.of("FlexContainer", STORED, CONTAINER, "GridContainer"), templates(storedPage.getChildren()));
  }

  @Test
  @SneakyThrows
  public void createPageFromTemplateSavesEachContainerWithAnAcceptedTemplate() {
    PageCreateModel pageModel = mock(PageCreateModel.class);
    when(pageModel.getPageSiteType()).thenReturn(SITE_KEY.getTypeName());
    when(pageModel.getPageSiteName()).thenReturn(SITE_KEY.getName());
    when(pageModel.getPageName()).thenReturn(PAGE_KEY.getName());
    when(pageModel.getPageTemplateId()).thenReturn(2l);
    when(portalConfig.getAccessPermissions()).thenReturn(new String[] { "site permission" });
    when(portalConfig.getEditPermission()).thenReturn("site edit permission");
    when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(portalConfig);
    when(aclService.canEditNavigation(SITE_KEY, TEST_USER)).thenReturn(true);
    PageTemplate pageTemplate = mock(PageTemplate.class);
    when(pageTemplate.getContent()).thenReturn("""
        {"children":[{"template":"system:/groovy/portal/webui/container/UIPageLayout.gtmpl","children":[
          {"storageId":"600","template":"FlexContainer","children":[
            {"template":"war:/groovy/other/Other.gtmpl","children":[]},
            {"template":"CellContainer","children":[]}]}]}]}
        """);
    when(pageTemplateService.getPageTemplate(2l)).thenReturn(pageTemplate);

    pageLayoutService.createPage(pageModel, TEST_USER);

    ArgumentCaptor<Page> savedPage = ArgumentCaptor.forClass(Page.class);
    verify(layoutService).save(any(PageContext.class), savedPage.capture());
    assertEquals(List.of(PAGE_LAYOUT, "FlexContainer", CONTAINER, "CellContainer"),
                 templates(savedPage.getValue().getChildren()));
  }

  @Test
  public void importPageLayoutKeepsTheTemplatesOfTheImportedFile() throws Exception {
    Page storedPage = storedPage();
    PageContext pageContext = mock(PageContext.class);
    when(layoutService.getPageContext(any())).thenReturn(pageContext);
    Page importedPage = submittedPage(templated(null,
                                                OTHER_TEMPLATE,
                                                templated(null, "FlexContainer", templated(null, OTHER_TEMPLATE))));

    PageContext savedPageContext = pageLayoutService.importPageLayout(PAGE_KEY.format(), importedPage, TEST_USER);

    assertEquals(List.of(OTHER_TEMPLATE, "FlexContainer", OTHER_TEMPLATE), templates(storedPage.getChildren()));
    verify(importedPage).resetStorage();
    verify(layoutService).save(storedPage);
    verify(listenerService).broadcast(PageLayoutService.PAGE_UPDATED_EVENT, TEST_USER, PAGE_KEY.format());
    verify(listenerService).broadcast(PageLayoutService.PAGE_PUBLISHED_EVENT, TEST_USER, PAGE_KEY.format());
    assertSame(pageContext, savedPageContext);
  }

  @Test
  public void importPageLayoutRefusesAContainerThePageDoesNotHold() throws Exception {
    Page storedPage = storedPage();
    ArrayList<ModelObject> storedChildren = storedPage.getChildren();
    Page importedPage = submittedPage(container("999"));

    IllegalStateException exception = assertThrows(IllegalStateException.class,
                                                   () -> pageLayoutService.importPageLayout(PAGE_KEY.format(),
                                                                                            importedPage,
                                                                                            TEST_USER));

    assertEquals("layout.pageOutdatedError", exception.getMessage());
    verify(importedPage, never()).resetStorage();
    assertSame(storedChildren, storedPage.getChildren());
    verify(layoutService, never()).save(any(Page.class));
    verify(listenerService, never()).broadcast(any(String.class), any(), any());
  }

  @Test
  public void importPageLayoutRefusesAUserWhoCantEditThePage() {
    when(layoutService.getPage(PAGE_KEY)).thenReturn(new Page("1"));

    assertThrows(IllegalAccessException.class,
                 () -> pageLayoutService.importPageLayout(PAGE_KEY.format(), new Page(), TEST_USER));

    verify(layoutService, never()).save(any(Page.class));
  }

  @Test
  public void restorePageLayout() throws IllegalAccessException, ObjectNotFoundException {
    assertThrows(ObjectNotFoundException.class, () -> pageLayoutService.restorePageLayout(PAGE_KEY, TEST_USER));
    when(layoutService.getPageContext(PAGE_KEY)).thenReturn(pageContext);
    assertThrows(IllegalAccessException.class, () -> pageLayoutService.restorePageLayout(PAGE_KEY, TEST_USER));
    when(aclService.canEditPage(PAGE_KEY, TEST_USER)).thenReturn(true);
    when(pageContext.getState()).thenReturn(pageState);

    assertThrows(IllegalStateException.class, () -> pageLayoutService.restorePageLayout(PAGE_KEY, TEST_USER));
    verify(userPortalConfigService).restorePage(PAGE_KEY, ImportMode.RESTORE_DEFAULTS);

    when(userPortalConfigService.restorePage(PAGE_KEY, ImportMode.RESTORE_DEFAULTS)).thenReturn(true);
    List<String> accessPermissions = Arrays.asList("access", "permissions");
    String editPermission = "edit permission";
    when(pageState.getAccessPermissions()).thenReturn(accessPermissions);
    when(pageState.getEditPermission()).thenReturn(editPermission);

    PageContext result = pageLayoutService.restorePageLayout(PAGE_KEY, TEST_USER);
    assertEquals(pageContext, result);
    verify(pageState).setAccessPermissions(accessPermissions);
    verify(pageState).setEditPermission(editPermission);
    verify(pageContext).setState(pageState);
    verify(layoutService).save(pageContext);
    verify(listenerService).broadcast(PageLayoutService.PAGE_UPDATED_EVENT, TEST_USER, PAGE_KEY.format());
  }

  @Test
  public void updatePageLink() throws IllegalAccessException, IllegalStateException, ObjectNotFoundException {
    String link = "https://meeds.io";
    assertThrows(ObjectNotFoundException.class, () -> pageLayoutService.updatePageLink(PAGE_KEY, link, TEST_USER));
    when(layoutService.getPageContext(PAGE_KEY)).thenReturn(pageContext);
    assertThrows(IllegalAccessException.class, () -> pageLayoutService.updatePageLink(PAGE_KEY, link, TEST_USER));
    when(aclService.canEditPage(PAGE_KEY, TEST_USER)).thenReturn(true);
    when(pageContext.getState()).thenReturn(pageState);
    assertThrows(IllegalStateException.class, () -> pageLayoutService.updatePageLink(PAGE_KEY, link, TEST_USER));
    when(pageState.getType()).thenReturn(PageType.LINK.name());
    pageLayoutService.updatePageLink(PAGE_KEY, link, TEST_USER);
    verify(layoutService).save(pageContext);
    verify(pageState).setLink(link);
  }

  @Test
  public void updatePageLinkWithAcceptedLinks() throws IllegalAccessException, IllegalStateException, ObjectNotFoundException {
    when(layoutService.getPageContext(PAGE_KEY)).thenReturn(pageContext);
    when(aclService.canEditPage(PAGE_KEY, TEST_USER)).thenReturn(true);
    when(pageContext.getState()).thenReturn(pageState);
    when(pageState.getType()).thenReturn(PageType.LINK.name());
    for (String link : ACCEPTED_LINKS) {
      pageLayoutService.updatePageLink(PAGE_KEY, link, TEST_USER);
      verify(pageState).setLink(link);
    }
    verify(layoutService, times(ACCEPTED_LINKS.size())).save(pageContext);
  }

  @Test
  public void updatePageLinkRefusesAnAddressThatIsNotAPathOfTheSiteNorAnHttpUrl() {
    when(layoutService.getPageContext(PAGE_KEY)).thenReturn(pageContext);
    when(aclService.canEditPage(PAGE_KEY, TEST_USER)).thenReturn(true);
    when(pageContext.getState()).thenReturn(pageState);
    when(pageState.getType()).thenReturn(PageType.LINK.name());
    for (String link : REFUSED_LINKS) {
      IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                                                      () -> pageLayoutService.updatePageLink(PAGE_KEY, link, TEST_USER),
                                                      String.valueOf(link));
      assertEquals(PageLayoutService.LINK_NOT_ACCEPTED, refusal.getMessage(), String.valueOf(link));
    }
    verify(pageState, never()).setLink(any());
    verify(layoutService, never()).save(pageContext);
  }

  @Test
  public void updatePageLinkAnswersTheAccessAndTheTypeBeforeTheAddress() {
    String refused = "javascript:alert(1)";
    assertThrows(ObjectNotFoundException.class, () -> pageLayoutService.updatePageLink(PAGE_KEY, refused, TEST_USER));
    when(layoutService.getPageContext(PAGE_KEY)).thenReturn(pageContext);
    assertThrows(IllegalAccessException.class, () -> pageLayoutService.updatePageLink(PAGE_KEY, refused, TEST_USER));
    when(aclService.canEditPage(PAGE_KEY, TEST_USER)).thenReturn(true);
    when(pageContext.getState()).thenReturn(pageState);
    assertThrows(IllegalStateException.class, () -> pageLayoutService.updatePageLink(PAGE_KEY, refused, TEST_USER));
  }

  @Test
  public void updatePagePermissions() throws IllegalAccessException, ObjectNotFoundException {
    List<String> accessPermissions = Arrays.asList("access", "permissions");
    String editPermission = "edit permission";
    PermissionUpdateModel permissionModel = new PermissionUpdateModel(accessPermissions, editPermission);
    assertThrows(ObjectNotFoundException.class,
                 () -> pageLayoutService.updatePagePermissions(PAGE_KEY, permissionModel, TEST_USER));
    when(layoutService.getPageContext(PAGE_KEY)).thenReturn(pageContext);
    assertThrows(IllegalAccessException.class,
                 () -> pageLayoutService.updatePagePermissions(PAGE_KEY, permissionModel, TEST_USER));
    verify(listenerService, never()).broadcast(eq(PageLayoutService.PAGE_PERMISSIONS_UPDATED_EVENT), any(), any());
    when(aclService.canEditPage(PAGE_KEY, TEST_USER)).thenReturn(true);
    when(pageContext.getState()).thenReturn(pageState);
    pageLayoutService.updatePagePermissions(PAGE_KEY, permissionModel, TEST_USER);
    verify(layoutService).save(pageContext);
    verify(pageState).setEditPermission(permissionModel.getEditPermission());
    verify(pageState).setAccessPermissions(permissionModel.getAccessPermissions());
    verify(listenerService).broadcast(PageLayoutService.PAGE_PERMISSIONS_UPDATED_EVENT, TEST_USER, PAGE_KEY.format());
  }

  @Test
  @SneakyThrows
  public void createPageRefusesAnInvalidEditPermission() {
    PageCreateModel pageModel = mock(PageCreateModel.class);
    when(pageModel.getPageSiteType()).thenReturn(SITE_KEY.getTypeName());
    when(pageModel.getPageSiteName()).thenReturn(SITE_KEY.getName());
    when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(portalConfig);
    when(aclService.canEditNavigation(SITE_KEY, TEST_USER)).thenReturn(true);
    when(aclService.getGuestsGroup()).thenReturn(GUESTS_GROUP);

    for (String permission : REFUSED_PERMISSIONS) {
      when(pageModel.getEditPermission()).thenReturn(permission);
      assertEquals(LayoutPermissionValidator.INVALID_EDIT_PERMISSION,
                   assertThrows(IllegalArgumentException.class,
                                () -> pageLayoutService.createPage(pageModel, TEST_USER)).getMessage(),
                   permission);
    }
    verify(layoutService, never()).save(any(PageContext.class), any(Page.class));
  }

  @Test
  @SneakyThrows
  public void createPageTakesTheSiteEditPermissionAsStored() {
    PageCreateModel pageModel = mock(PageCreateModel.class);
    when(pageModel.getPageSiteType()).thenReturn(SITE_KEY.getTypeName());
    when(pageModel.getPageSiteName()).thenReturn(SITE_KEY.getName());
    when(pageModel.getPageName()).thenReturn(PAGE_KEY.getName());
    when(pageModel.getPageTitle()).thenReturn("pageTitle");
    when(pageModel.getPageTemplateId()).thenReturn(2l);
    PageTemplate pageTemplate = mock(PageTemplate.class);
    when(pageTemplate.getContent()).thenReturn("{}");
    when(pageTemplateService.getPageTemplate(2l)).thenReturn(pageTemplate);
    when(layoutService.getPortalConfig(SITE_KEY)).thenReturn(portalConfig);
    when(portalConfig.getAccessPermissions()).thenReturn(new String[] { "*:/platform/users" });
    when(portalConfig.getEditPermission()).thenReturn(UserACL.EVERYONE);
    when(aclService.canEditNavigation(SITE_KEY, TEST_USER)).thenReturn(true);

    pageLayoutService.createPage(pageModel, TEST_USER);

    verify(layoutService).save(any(PageContext.class),
                               argThat((Page p) -> UserACL.EVERYONE.equals(p.getEditPermission())));
  }

  @Test
  @SneakyThrows
  public void updatePagePermissionsRefusesAnInvalidEditPermission() {
    when(layoutService.getPageContext(PAGE_KEY)).thenReturn(pageContext);
    when(aclService.canEditPage(PAGE_KEY, TEST_USER)).thenReturn(true);
    when(aclService.getGuestsGroup()).thenReturn(GUESTS_GROUP);
    when(pageContext.getState()).thenReturn(pageState);
    when(pageState.getEditPermission()).thenReturn("*:/platform/users");

    for (String permission : REFUSED_PERMISSIONS) {
      PermissionUpdateModel permissionModel = new PermissionUpdateModel(List.of("*:/platform/users"), permission);
      assertEquals(LayoutPermissionValidator.INVALID_EDIT_PERMISSION,
                   assertThrows(IllegalArgumentException.class,
                                () -> pageLayoutService.updatePagePermissions(PAGE_KEY, permissionModel, TEST_USER))
                                                                                                            .getMessage(),
                   permission);
    }
    verify(pageState, never()).setEditPermission(any());
    verify(pageState, never()).setAccessPermissions(any());
    verify(layoutService, never()).save(pageContext);
    verify(listenerService, never()).broadcast(eq(PageLayoutService.PAGE_PERMISSIONS_UPDATED_EVENT), any(), any());
  }

  @Test
  @SneakyThrows
  public void updatePagePermissionsAcceptsAnUnchangedEditPermissionInItsOtherForm() {
    when(layoutService.getPageContext(PAGE_KEY)).thenReturn(pageContext);
    when(aclService.canEditPage(PAGE_KEY, TEST_USER)).thenReturn(true);
    when(aclService.getGuestsGroup()).thenReturn(GUESTS_GROUP);
    when(pageContext.getState()).thenReturn(pageState);
    when(pageState.getEditPermission()).thenReturn(GUESTS_GROUP);
    PermissionUpdateModel permissionModel = new PermissionUpdateModel(List.of("*:/platform/users"), "*:" + GUESTS_GROUP);

    pageLayoutService.updatePagePermissions(PAGE_KEY, permissionModel, TEST_USER);

    verify(pageState).setAccessPermissions(List.of("*:/platform/users"));
    verify(pageState).setEditPermission("*:" + GUESTS_GROUP);
    verify(layoutService).save(pageContext);
  }

  @Test
  @SneakyThrows
  public void updatePagePermissionsSavesAnAccessChangeWithTheStoredEditPermission() {
    when(layoutService.getPageContext(PAGE_KEY)).thenReturn(pageContext);
    when(aclService.canEditPage(PAGE_KEY, TEST_USER)).thenReturn(true);
    when(pageContext.getState()).thenReturn(pageState);
    when(pageState.getEditPermission()).thenReturn(UserACL.EVERYONE);
    PermissionUpdateModel permissionModel = new PermissionUpdateModel(List.of("*:/platform/users"), UserACL.EVERYONE);

    pageLayoutService.updatePagePermissions(PAGE_KEY, permissionModel, TEST_USER);

    verify(pageState).setAccessPermissions(List.of("*:/platform/users"));
    verify(pageState).setEditPermission(UserACL.EVERYONE);
    verify(layoutService).save(pageContext);
  }

  private static void collectWindows(ModelObject element, List<Application> windows) {
    if (element instanceof Application application) {
      windows.add(application);
    } else if (element instanceof Container container && container.getChildren() != null) {
      container.getChildren().forEach(child -> collectWindows(child, windows));
    }
  }

  private void assertDraftRefused(ModelObject... submittedChildren) throws Exception {
    Page storedPage = storedPage();
    ArrayList<ModelObject> storedChildren = storedPage.getChildren();
    Page submittedPage = submittedPage(submittedChildren);

    IllegalStateException exception = assertThrows(IllegalStateException.class,
                                                   () -> pageLayoutService.updatePageLayout(PAGE_KEY.format(),
                                                                                            submittedPage,
                                                                                            false,
                                                                                            TEST_USER));
    assertEquals("layout.pageOutdatedError", exception.getMessage());
    assertSame(storedChildren, storedPage.getChildren());
    verify(layoutService, never()).save(any(Page.class));
    verify(listenerService, never()).broadcast(any(String.class), any(), any());
  }

  private void assertPublishRefused(ModelObject... submittedChildren) throws Exception {
    Page storedPage = layoutService.getPage(PAGE_KEY);
    ArrayList<ModelObject> storedChildren = storedPage.getChildren();
    Page submittedPage = submittedPage(submittedChildren);

    IllegalStateException exception = assertThrows(IllegalStateException.class,
                                                   () -> pageLayoutService.updatePageLayout(PAGE_KEY.format(),
                                                                                            submittedPage,
                                                                                            true,
                                                                                            TEST_USER));
    assertEquals("layout.pageOutdatedError", exception.getMessage());
    verify(submittedPage, never()).resetStorage();
    assertSame(storedChildren, storedPage.getChildren());
    verify(layoutService, never()).save(any(Page.class));
    verify(listenerService, never()).broadcast(any(String.class), any(), any());
  }

  private Page draftPage(String owner, ModelObject... children) {
    return draftPage(owner, true, children);
  }

  /**
   * @return the draft page the editor creates for the given user, holding the
   *         given elements, which the tested user may edit or not
   */
  private Page draftPage(String owner, boolean editable, ModelObject... children) {
    PageKey draftPageKey = new PageKey(PAGE_KEY.getSite(), PAGE_KEY.getName() + "_draft_" + owner);
    Page draftPage = new Page("2");
    draftPage.setChildren(new ArrayList<>(Arrays.asList(children)));
    when(layoutService.getPage(draftPageKey)).thenReturn(draftPage);
    when(aclService.canEditPage(draftPageKey, TEST_USER)).thenReturn(editable);
    return draftPage;
  }

  /**
   * @return the stored page the tests edit, holding the containers 10 to 13
   *         and the windows 20 to 22
   */
  private Page storedPage() {
    Page storedPage = new Page("1");
    storedPage.setChildren(new ArrayList<>(List.of(container("10",
                                                            container("11", window("20")),
                                                            container("12",
                                                                      window("21"),
                                                                      container("13", window("22")))))));
    when(layoutService.getPage(PAGE_KEY)).thenReturn(storedPage);
    when(aclService.canEditPage(PAGE_KEY, TEST_USER)).thenReturn(true);
    return storedPage;
  }

  /**
   * @return a page layout to save, whose storage checks, which resolve the
   *         window states through the container, are stubbed
   */
  private Page submittedPage(ModelObject... children) throws Exception {
    Page submittedPage = spy(new Page());
    submittedPage.setChildren(new ArrayList<>(Arrays.asList(children)));
    lenient().doNothing().when(submittedPage).checkStorage();
    lenient().doNothing().when(submittedPage).resetStorage();
    return submittedPage;
  }

  private static ModelObject[] newContainers(List<String> templates) {
    return templates.stream().map(template -> templated(null, template)).toArray(ModelObject[]::new);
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

  private Page newPageWithWindow(String storageId) {
    Container container = new Container();
    container.setChildren(new ArrayList<>(Collections.singleton(new Application(storageId))));
    Page newPage = new Page();
    newPage.setChildren(new ArrayList<>(Collections.singleton(container)));
    return newPage;
  }

  private PageCreateModel linkPageModel(String link) {
    return new PageCreateModel("link",
                               "Link",
                               SITE_KEY.getTypeName(),
                               SITE_KEY.getName(),
                               PageType.LINK.name(),
                               link,
                               null,
                               null,
                               null);
  }

}

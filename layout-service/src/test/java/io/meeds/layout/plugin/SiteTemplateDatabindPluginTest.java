/*
 * This file is part of the Meeds project (https://meeds.io/).
 *
 * Copyright (C) 2020 - 2025 Meeds Association contact@meeds.io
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

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.zip.ZipInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import io.meeds.layout.model.LayoutModel;
import io.meeds.layout.model.SiteTemplate;
import io.meeds.layout.model.SiteTemplateDatabind;
import io.meeds.layout.model.TopBarMenuCardImageFile;
import io.meeds.layout.plugin.translation.SiteTemplateTranslationPlugin;
import io.meeds.layout.service.NavigationLayoutService;
import io.meeds.layout.service.PageExtensionDataService;
import io.meeds.layout.service.PageLayoutService;
import io.meeds.layout.service.PortletInstanceService;
import io.meeds.layout.service.SiteTemplateService;
import io.meeds.layout.service.TopBarMenuCardImageService;
import io.meeds.layout.util.JsonUtils;
import org.exoplatform.portal.mop.Utils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.tuple.Pair;
import org.exoplatform.commons.exception.ObjectNotFoundException;
import org.exoplatform.portal.config.model.ApplicationState;
import org.exoplatform.portal.config.model.Page;
import org.exoplatform.portal.config.model.PortalConfig;
import org.exoplatform.portal.config.serialize.model.SiteLayout;
import org.exoplatform.portal.mop.SiteKey;
import org.exoplatform.portal.mop.SiteType;
import org.exoplatform.portal.mop.navigation.NodeContext;
import org.exoplatform.portal.mop.page.PageContext;
import org.exoplatform.portal.mop.page.PageKey;
import org.exoplatform.portal.mop.service.DescriptionService;
import org.exoplatform.portal.mop.service.LayoutService;
import org.exoplatform.portal.mop.service.NavigationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import org.exoplatform.commons.file.services.FileService;
import org.exoplatform.portal.config.UserACL;
import org.exoplatform.services.security.Identity;
import org.exoplatform.social.attachment.AttachmentService;
import org.exoplatform.social.core.manager.IdentityManager;

import io.meeds.social.databind.model.DatabindReport;
import io.meeds.social.databind.service.DatabindService;
import io.meeds.social.translation.service.TranslationService;

import lombok.SneakyThrows;

@SpringBootTest(classes = { SiteTemplateDatabindPlugin.class, })
@ExtendWith(MockitoExtension.class)
class SiteTemplateDatabindPluginTest {

  private static final Map<String, ImportedLink> IMPORTED_LINKS = new LinkedHashMap<>();

  static {
    IMPORTED_LINKS.put("script", new ImportedLink("LINK", "javascript:alert(1)", null));
    IMPORTED_LINKS.put("scriptCase", new ImportedLink("LINK", "JavaScript:alert(document.domain)", null));
    IMPORTED_LINKS.put("scriptSlashes", new ImportedLink("LINK", "javascript://x%0aalert(1)", null));
    IMPORTED_LINKS.put("scriptTab", new ImportedLink("LINK", "\tjavascript:alert(1)", null));
    IMPORTED_LINKS.put("data", new ImportedLink("LINK", "data:text/html,x", null));
    IMPORTED_LINKS.put("noScheme", new ImportedLink("LINK", "www.meeds.io", null));
    IMPORTED_LINKS.put("url", new ImportedLink("LINK", "https://meeds.io/team?x=1#top", "https://meeds.io/team?x=1#top"));
    IMPORTED_LINKS.put("path", new ImportedLink("LINK", "/portal/dw/home", "/portal/dw/home"));
    IMPORTED_LINKS.put("mail", new ImportedLink("LINK", "mailto:contact@meeds.io", "mailto:contact@meeds.io"));
    IMPORTED_LINKS.put("phone", new ImportedLink("LINK", "TEL:+33123456789", "TEL:+33123456789"));
    IMPORTED_LINKS.put("page", new ImportedLink("PAGE", null, null));
  }

  private static final TopBarMenuCardImageFile CARD_IMAGE =
                                                          new TopBarMenuCardImageFile("menu", "offers", "a.png", "image/png", "iVBORw==");

  @Mock
  private Identity                   userIdentity;

  @MockitoBean
  private PageExtensionDataService pageExtensionDataService;

  @MockitoBean
  private TopBarMenuCardImageService topBarMenuCardImageService;

  @MockitoBean
  private SiteTemplateService        siteTemplateService;

  @MockitoBean
  LayoutService                      layoutService;

  @MockitoBean
  private DatabindService            databindService;

  @MockitoBean
  private FileService                fileService;

  @MockitoBean
  private TranslationService         translationService;

  @MockitoBean
  private AttachmentService          attachmentService;

  @MockitoBean
  private NavigationService          navigationService;

  @MockitoBean
  private PortletInstanceService     portletInstanceService;

  @MockitoBean
  private NavigationLayoutService    navigationLayoutService;

  @MockitoBean
  DescriptionService                 descriptionService;

  @MockitoBean
  PageLayoutService                  pageLayoutService;

  @MockitoBean
  private UserACL                    userAcl;

  @MockitoBean
  private IdentityManager            identityManager;

  @Autowired
  private SiteTemplateDatabindPlugin siteTemplateDatabindPlugin;

  private record ImportedLink(String type, String link, String expected) {
  }

  @Test
  void getObjectType() {
    assertEquals(SiteTemplateDatabindPlugin.OBJECT_TYPE, siteTemplateDatabindPlugin.getObjectType());
  }

  @Test
  void canHandleDatabind() {
    assertTrue(siteTemplateDatabindPlugin.canHandleDatabind("SiteTemplate", "1"));
    assertFalse(siteTemplateDatabindPlugin.canHandleDatabind("ObjectInstance", "1"));
  }

  @Test
  void serialize() throws ObjectNotFoundException {
    ZipOutputStream zipOutputStream = mock(ZipOutputStream.class);
    SiteTemplate siteTemplate = mock(SiteTemplate.class);
    PortalConfig portalConfig = mock(PortalConfig.class);
    SiteLayout siteLayout = mock(SiteLayout.class);
    when(siteTemplate.getLayout()).thenReturn("layout");
    when(portalConfig.getPortalLayout()).thenReturn(siteLayout);
    when(siteTemplateService.getSiteTemplate(anyLong(), any(Locale.class))).thenReturn(siteTemplate);
    when(layoutService.getPortalConfig(any(SiteKey.class))).thenReturn(portalConfig);

    siteTemplateDatabindPlugin.serialize("1", zipOutputStream, "root");

    verify(siteTemplateService, times(1)).getSiteTemplate(1L, Locale.getDefault());

  }

  @Test
  @SneakyThrows
  void serializeCarriesTheImagesOfTheMenuCards() {
    SiteTemplate siteTemplate = mock(SiteTemplate.class);
    PortalConfig portalConfig = mock(PortalConfig.class);
    when(siteTemplate.getLayout()).thenReturn("layout");
    when(portalConfig.getId()).thenReturn(7l);
    when(portalConfig.getPortalLayout()).thenReturn(mock(SiteLayout.class));
    when(siteTemplateService.getSiteTemplate(anyLong(), any(Locale.class))).thenReturn(siteTemplate);
    when(layoutService.getPortalConfig(any(SiteKey.class))).thenReturn(portalConfig);
    when(topBarMenuCardImageService.exportSiteImages(7l)).thenReturn(List.of(CARD_IMAGE));

    ByteArrayOutputStream archive = new ByteArrayOutputStream();
    try (ZipOutputStream zipOutputStream = new ZipOutputStream(archive)) {
      siteTemplateDatabindPlugin.serialize("1", zipOutputStream, "root");
    }

    String config = null;
    try (ZipInputStream zipInputStream = new ZipInputStream(new ByteArrayInputStream(archive.toByteArray()))) {
      ZipEntry entry;
      while ((entry = zipInputStream.getNextEntry()) != null) {
        if (entry.getName().endsWith(SiteTemplateDatabindPlugin.CONFIG_JSON)) {
          config = new String(zipInputStream.readAllBytes(), StandardCharsets.UTF_8);
        }
      }
    }
    assertEquals(List.of(CARD_IMAGE), JsonUtils.fromJsonString(config, SiteTemplateDatabind.class).getMenuCardImages());
  }

  @Test
  @SneakyThrows
  void deserializeGivesTheMenuCardImagesToTheSiteItCreatesOnly() {
    org.exoplatform.social.core.identity.model.Identity superUserIdentity =
                                                                          mock(org.exoplatform.social.core.identity.model.Identity.class);
    lenient().when(superUserIdentity.getId()).thenReturn("29");
    lenient().when(userAcl.getSuperUser()).thenReturn("root");
    lenient().when(identityManager.getOrCreateUserIdentity("root")).thenReturn(superUserIdentity);
    File zipFile = File.createTempFile("test", ".zip");
    try (FileOutputStream fos = new FileOutputStream(zipFile); ZipOutputStream zos = new ZipOutputStream(fos)) {
      addJsonToZip(zos,
                   "site1/config.json",
                   "{\"names\":{\"en\":\"Demo\"},\"menuCardImages\":" + JsonUtils.toJsonString(List.of(CARD_IMAGE))
                       + ",\"siteDefinition\":{\"name\":\"name1\",\"type\":\"PORTAL\",\"layout\":"
                       + JsonUtils.toJsonString(new LayoutModel()) + "}}");
    }
    PortalConfig portalConfig = mock(PortalConfig.class);
    lenient().when(portalConfig.getId()).thenReturn(7l);
    when(portalConfig.getSiteKey()).thenReturn(SiteKey.portal("name1"));
    when(navigationService.loadNode(any(SiteKey.class))).thenReturn(mock(NodeContext.class));
    when(siteTemplateService.createSiteTemplate(any(SiteTemplate.class),
                                                any(SiteKey.class),
                                                anyString(),
                                                anyBoolean())).thenReturn(new SiteTemplate());

    // A stored site keeps its layout, and the images of the cards it holds
    when(layoutService.getPortalConfig(anyString(), anyString())).thenReturn(portalConfig);
    siteTemplateDatabindPlugin.deserialize(zipFile, null, "admin").join();
    verify(topBarMenuCardImageService, never()).importSiteImages(anyLong(), any(), anyLong());

    clearInvocations(siteTemplateService);
    when(layoutService.getPortalConfig(anyString(), anyString())).thenReturn(null, portalConfig);
    siteTemplateDatabindPlugin.deserialize(zipFile, null, "admin").join();
    // Before the template is made from the site: its images are copied with it
    InOrder inOrder = inOrder(layoutService, topBarMenuCardImageService, siteTemplateService);
    inOrder.verify(layoutService).create(any(PortalConfig.class));
    inOrder.verify(topBarMenuCardImageService).importSiteImages(eq(7l), eq(List.of(CARD_IMAGE)), anyLong());
    inOrder.verify(siteTemplateService)
           .createSiteTemplate(any(SiteTemplate.class), eq(SiteKey.portal("name1")), anyString(), anyBoolean());
  }

  @Test
  @SneakyThrows
  void serializeKeepsTheDataAddOnsHoldAboutAPage() {
    SiteTemplate siteTemplate = mock(SiteTemplate.class);
    PortalConfig portalConfig = mock(PortalConfig.class);
    when(siteTemplate.getLayout()).thenReturn("layout");
    when(portalConfig.getPortalLayout()).thenReturn(mock(SiteLayout.class));
    when(siteTemplateService.getSiteTemplate(anyLong(), any(Locale.class))).thenReturn(siteTemplate);
    when(layoutService.getPortalConfig(any(SiteKey.class))).thenReturn(portalConfig);
    Page page = new Page("portal_template", "layout", "home");
    when(layoutService.findPages(any(SiteKey.class))).thenReturn(List.of(new PageContext(page.getPageKey(),
                                                                                       Utils.toPageState(page))));
    lenient().when(layoutService.getPage(page.getPageKey())).thenReturn(page);
    when(pageExtensionDataService.exportData(page.getPageKey())).thenReturn(Map.of("files", "data"));

    ByteArrayOutputStream archive = new ByteArrayOutputStream();
    try (ZipOutputStream zipOutputStream = new ZipOutputStream(archive)) {
      siteTemplateDatabindPlugin.serialize("1", zipOutputStream, "root");
    }

    Map<String, String> exportedPages = new HashMap<>();
    try (ZipInputStream zipInputStream = new ZipInputStream(new ByteArrayInputStream(archive.toByteArray()))) {
      ZipEntry entry;
      while ((entry = zipInputStream.getNextEntry()) != null) {
        exportedPages.put(entry.getName(), new String(zipInputStream.readAllBytes(), StandardCharsets.UTF_8));
      }
    }
    String exportedPage = exportedPages.entrySet()
                                       .stream()
                                       .filter(entry -> entry.getKey().endsWith("/pages/home.json"))
                                       .map(Map.Entry::getValue)
                                       .findFirst()
                                       .orElseThrow();
    assertEquals(Map.of("files", "data"), JsonUtils.fromJsonString(exportedPage, LayoutModel.class).getExtensionData());
  }

  @Test
  @SneakyThrows
  @SuppressWarnings("unchecked")
  void deserialize() {
    File zipFile = createZipFileWithTwoJsonFiles();
    SiteTemplate siteTemplate = mock(SiteTemplate.class);
    PortalConfig portalConfig = mock(PortalConfig.class);
    SiteKey siteKey = mock(SiteKey.class);

    when(siteKey.getType()).thenReturn(SiteType.PORTAL);
    when(siteKey.getName()).thenReturn("site1");
    when(portalConfig.getSiteKey()).thenReturn(siteKey);
    when(siteTemplateService.getSiteTemplate(anyLong(), any(Locale.class))).thenReturn(siteTemplate);
    when(layoutService.getPortalConfig(any(SiteKey.class))).thenReturn(portalConfig);
    when(layoutService.getPortalConfig(anyString(), anyString())).thenReturn(portalConfig);
    when(siteTemplateService.createSiteTemplate(any(SiteTemplate.class),
                                                any(SiteKey.class),
                                                anyString(),
                                                anyBoolean())).thenReturn(new SiteTemplate());
    NodeContext<NodeContext<Object>> parentNode = (NodeContext<NodeContext<Object>>) mock(NodeContext.class); // NOSONAR
    when(parentNode.getId()).thenReturn("85");
    when(navigationService.loadNode(any(SiteKey.class))).thenReturn(parentNode);

    // When
    CompletableFuture<Pair<DatabindReport, File>> futureReport = siteTemplateDatabindPlugin.deserialize(zipFile, null, "admin");

    DatabindReport report = futureReport.thenApply(Pair::getLeft).join();

    // Then
    assertNotNull(report);
    assertTrue(report.isSuccess());
    assertEquals(2, report.getProcessedItems().size());
    assertTrue(report.getProcessedItems().contains("name1"));
    assertTrue(report.getProcessedItems().contains("name2"));

    verify(siteTemplateService, times(2)).createSiteTemplate(any(SiteTemplate.class),
                                                             any(SiteKey.class),
                                                             anyString(),
                                                             anyBoolean());
  }

  /**
   * An archive exported by another instance names its containers and windows
   * by storage id: the import creates the site layout and the pages from the
   * content and preferences the archive carries, copies no window stored on
   * this instance and hands the storage nothing it would refuse for an id.
   */
  @Test
  @SneakyThrows
  @SuppressWarnings("unchecked")
  void deserializeCopiesNoStoredWindowOfAnArchive() {
    File zipFile = createZipFileWithStorageIds();
    org.exoplatform.social.core.identity.model.Identity superUserIdentity =
                                                                          mock(org.exoplatform.social.core.identity.model.Identity.class);
    when(superUserIdentity.getId()).thenReturn("29");
    when(userAcl.getSuperUser()).thenReturn("root");
    when(identityManager.getOrCreateUserIdentity("root")).thenReturn(superUserIdentity);
    PortalConfig portalConfig = mock(PortalConfig.class);
    SiteKey siteKey = mock(SiteKey.class);
    lenient().when(siteKey.getType()).thenReturn(SiteType.PORTAL);
    lenient().when(siteKey.getName()).thenReturn("site1");
    when(portalConfig.getSiteKey()).thenReturn(siteKey);
    when(layoutService.getPortalConfig(anyString(), anyString())).thenReturn(null, portalConfig);
    when(siteTemplateService.createSiteTemplate(any(SiteTemplate.class),
                                                any(SiteKey.class),
                                                anyString(),
                                                anyBoolean())).thenReturn(new SiteTemplate());
    NodeContext<NodeContext<Object>> parentNode = (NodeContext<NodeContext<Object>>) mock(NodeContext.class); // NOSONAR
    lenient().when(parentNode.getId()).thenReturn("85");
    when(navigationService.loadNode(any(SiteKey.class))).thenReturn(parentNode);
    // The window a storage id of the archive would name on this instance
    when(layoutService.load(any(ApplicationState.class))).thenReturn(ArchiveLayoutFixtures.storedPreferences());
    when(layoutService.getId(any(ApplicationState.class))).thenReturn("stored/Portlet");

    DatabindReport report = siteTemplateDatabindPlugin.deserialize(zipFile, null, "admin").thenApply(Pair::getLeft).join();

    assertTrue(report.isSuccess());
    assertEquals(1, report.getProcessedItems().size());
    ArgumentCaptor<PortalConfig> createdSite = ArgumentCaptor.forClass(PortalConfig.class);
    verify(layoutService).create(createdSite.capture());
    ArchiveLayoutFixtures.assertNoStoredElement(createdSite.getValue().getPortalLayout());
    assertEquals("REVERSED", createdSite.getValue().getProperty("mobileOrder"));
    ArgumentCaptor<Page> publishedPage = ArgumentCaptor.forClass(Page.class);
    verify(pageLayoutService).updatePageLayout(anyString(), publishedPage.capture(), eq(true), eq("admin"));
    ArchiveLayoutFixtures.assertNoStoredElement(publishedPage.getValue());
    ArchiveLayoutFixtures.assertAcceptedByPublication(publishedPage.getValue());
    verify(pageExtensionDataService).importData(publishedPage.getValue().getPageKey(), Map.of("files", "data"), "admin");
    // Then on the page of the template made from that site, with the name of the
    // user who imports, once the add-ons have copied what anyone may copy
    ArgumentCaptor<SiteTemplate> createdTemplate = ArgumentCaptor.forClass(SiteTemplate.class);
    InOrder inOrder = inOrder(siteTemplateService, pageExtensionDataService);
    inOrder.verify(siteTemplateService)
           .createSiteTemplate(createdTemplate.capture(), any(SiteKey.class), anyString(), anyBoolean());
    inOrder.verify(pageExtensionDataService)
           .importData(new PageKey(SiteKey.portalTemplate(createdTemplate.getValue().getLayout()), "home"),
                       Map.of("files", "data"),
                       "admin");
    verify(layoutService, never()).load(any(ApplicationState.class));
  }

  private File createZipFileWithStorageIds() throws IOException {
    File tempFile = File.createTempFile("test", ".zip");
    try (FileOutputStream fos = new FileOutputStream(tempFile); ZipOutputStream zos = new ZipOutputStream(fos)) {
      addJsonToZip(zos,
                   "site1/config.json",
                   "{\"names\":{\"en\":\"Test Site\"},\"descriptions\":{\"en\":\"Desc\"},\"siteDefinition\":{"
                       + "\"name\":\"name1\",\"type\":\"PORTAL\",\"layout\":" + ArchiveLayoutFixtures.siteLayout() + "}}");
      addJsonToZip(zos, "site1/pages/home.json", "{\"extensionData\":{\"files\":\"data\"}," + ArchiveLayoutFixtures.page("portal", "name1", "home").trim().substring(1));
    }
    return tempFile;
  }

  @Test
  @SneakyThrows
  @SuppressWarnings("unchecked")
  void deserializeDropsALinkThatAPageDoesNotAccept() {
    File zipFile = createZipFileWithLinkPages();
    PortalConfig portalConfig = mock(PortalConfig.class);
    SiteKey siteKey = mock(SiteKey.class);
    org.exoplatform.social.core.identity.model.Identity superUserIdentity =
                                                                          mock(org.exoplatform.social.core.identity.model.Identity.class);
    // The plugin keeps the identifier after its first import: read or not, by test order
    lenient().when(superUserIdentity.getId()).thenReturn("1");
    when(userAcl.getSuperUser()).thenReturn("root");
    when(identityManager.getOrCreateUserIdentity("root")).thenReturn(superUserIdentity);
    when(portalConfig.getSiteKey()).thenReturn(siteKey);
    when(layoutService.getPortalConfig(anyString(), anyString())).thenReturn(portalConfig);
    when(siteTemplateService.createSiteTemplate(any(SiteTemplate.class),
                                                any(SiteKey.class),
                                                anyString(),
                                                anyBoolean())).thenReturn(new SiteTemplate());
    NodeContext<NodeContext<Object>> parentNode = (NodeContext<NodeContext<Object>>) mock(NodeContext.class); // NOSONAR
    when(navigationService.loadNode(any(SiteKey.class))).thenReturn(parentNode);

    DatabindReport report = siteTemplateDatabindPlugin.deserialize(zipFile, null, "admin").thenApply(Pair::getLeft).join();

    assertTrue(report.isSuccess());
    assertEquals(List.of("name1"), report.getProcessedItems());
    ArgumentCaptor<PageContext> saved = ArgumentCaptor.forClass(PageContext.class);
    verify(layoutService, times(IMPORTED_LINKS.size())).save(saved.capture());
    Map<String, String> savedLinks = new HashMap<>();
    saved.getAllValues().forEach(pageContext -> savedLinks.put(pageContext.getKey().getName(), pageContext.getState().getLink()));
    IMPORTED_LINKS.forEach((pageName, link) -> assertEquals(link.expected(), savedLinks.get(pageName), pageName));
  }

  private File createZipFileWithLinkPages() throws IOException {
    File tempFile = File.createTempFile("test", ".zip");
    try (FileOutputStream fos = new FileOutputStream(tempFile); ZipOutputStream zos = new ZipOutputStream(fos)) {
      addJsonToZip(zos,
                   "site1/config.json",
                   "{\"names\":{\"en\":\"Test Page\"}," + "\"descriptions\":{\"en\":\"Desc\"}," + "\"siteDefinition\":{"
                       + "\"name\":\"name1\"," + "\"type\":\"PORTAL\"," + "\"layout\":"
                       + JsonUtils.toJsonString(new LayoutModel()) + "}" + "}");
      for (Map.Entry<String, ImportedLink> entry : IMPORTED_LINKS.entrySet()) {
        LayoutModel page = new LayoutModel();
        page.setName(entry.getKey());
        page.setType(entry.getValue().type());
        page.setOwnerType("portal");
        page.setOwnerId("name1");
        page.setLink(entry.getValue().link());
        addJsonToZip(zos, "site1/pages/" + entry.getKey() + ".json", JsonUtils.toJsonString(page));
      }
    }
    return tempFile;
  }

  @Test
  void deserializeNamesTheTemplateInTheOnlyLanguageOfItsExport() {
    SiteTemplate created = importSiteTemplate("{\"fr\":\"Intranet démo\"}", "{\"fr\":\"Une description\"}");

    assertEquals("Intranet démo", created.getName());
    assertEquals("Une description", created.getDescription());
    assertTrue(StringUtils.isNotBlank(created.getLayout()));
    verifySavedNames(Map.of(Locale.FRENCH, "Intranet démo"));
    verifySavedDescriptions(Map.of(Locale.FRENCH, "Une description"));
  }

  @Test
  void deserializePrefersTheEnglishNameAndKeepsEveryTranslation() {
    SiteTemplate created = importSiteTemplate("{\"fr\":\"Démo\",\"en\":\"Demo\"}", "{\"fr\":\"Texte\",\"en\":\"Text\"}");

    assertEquals("Demo", created.getName());
    assertEquals("Text", created.getDescription());
    verifySavedNames(Map.of(Locale.FRENCH, "Démo", Locale.ENGLISH, "Demo"));
    verifySavedDescriptions(Map.of(Locale.FRENCH, "Texte", Locale.ENGLISH, "Text"));
  }

  @Test
  void deserializeIgnoresBlankLabels() {
    SiteTemplate created = importSiteTemplate("{\"en\":\"\",\"fr\":\"Démo\"}", "{\"en\":null,\"fr\":\" \"}");

    assertEquals("Démo", created.getName());
    assertNull(created.getDescription());
    verifySavedNames(Map.of(Locale.FRENCH, "Démo"));
    verifyNoSavedDescription();
  }

  @Test
  void deserializeNamesTheTemplateAfterItsSiteWhenTheExportHasNoLabel() {
    for (String labels : List.of("null", "{}")) {
      clearInvocations(siteTemplateService, translationService);

      SiteTemplate created = importSiteTemplate(labels, labels);

      assertEquals("name1", created.getName());
      assertNull(created.getDescription());
      verifySavedNames(Map.of(Locale.ENGLISH, "name1"));
      verifyNoSavedDescription();
    }
  }

  @SneakyThrows
  @SuppressWarnings("unchecked")
  private SiteTemplate importSiteTemplate(String names, String descriptions) {
    File zipFile = File.createTempFile("test", ".zip");
    try (FileOutputStream fos = new FileOutputStream(zipFile); ZipOutputStream zos = new ZipOutputStream(fos)) {
      addJsonToZip(zos,
                   "site1/config.json",
                   "{\"names\":" + names + ",\"descriptions\":" + descriptions
                       + ",\"siteDefinition\":{\"name\":\"name1\",\"type\":\"PORTAL\",\"layout\":"
                       + JsonUtils.toJsonString(new LayoutModel()) + "}}");
    }
    PortalConfig portalConfig = mock(PortalConfig.class);
    when(portalConfig.getSiteKey()).thenReturn(SiteKey.portal("name1"));
    when(layoutService.getPortalConfig(anyString(), anyString())).thenReturn(portalConfig);
    when(navigationService.loadNode(any(SiteKey.class))).thenReturn(mock(NodeContext.class));
    SiteTemplate storedSiteTemplate = new SiteTemplate();
    storedSiteTemplate.setId(12l);
    when(siteTemplateService.createSiteTemplate(any(SiteTemplate.class),
                                                any(SiteKey.class),
                                                anyString(),
                                                anyBoolean())).thenReturn(storedSiteTemplate);

    DatabindReport report = siteTemplateDatabindPlugin.deserialize(zipFile, null, "admin").thenApply(Pair::getLeft).join();

    assertTrue(report.isSuccess());
    ArgumentCaptor<SiteTemplate> created = ArgumentCaptor.forClass(SiteTemplate.class);
    verify(siteTemplateService).createSiteTemplate(created.capture(), any(SiteKey.class), eq("admin"), eq(true));
    return created.getValue();
  }

  @SneakyThrows
  private void verifySavedNames(Map<Locale, String> names) {
    verify(translationService).saveTranslationLabels(SiteTemplateTranslationPlugin.OBJECT_TYPE,
                                                     12l,
                                                     SiteTemplateTranslationPlugin.TITLE_FIELD_NAME,
                                                     names);
  }

  @SneakyThrows
  private void verifySavedDescriptions(Map<Locale, String> descriptions) {
    verify(translationService).saveTranslationLabels(SiteTemplateTranslationPlugin.OBJECT_TYPE,
                                                     "12",
                                                     SiteTemplateTranslationPlugin.DESCRIPTION_FIELD_NAME,
                                                     descriptions,
                                                     true);
  }

  @SneakyThrows
  private void verifyNoSavedDescription() {
    verify(translationService, never()).saveTranslationLabels(nullable(String.class),
                                                              nullable(String.class),
                                                              eq(SiteTemplateTranslationPlugin.DESCRIPTION_FIELD_NAME),
                                                              nullable(Map.class),
                                                              anyBoolean());
  }

  private File createZipFileWithTwoJsonFiles() throws IOException {
    File tempFile = File.createTempFile("test", ".zip");
    try (FileOutputStream fos = new FileOutputStream(tempFile); ZipOutputStream zos = new ZipOutputStream(fos)) {
      addJsonToZip(zos,
                   "site1/config.json",
                   "{\"names\":{\"en\":\"Test Page 2\"}," + "\"descriptions\":{\"en\":\"Desc 2\"}," + "\"siteDefinition\":{"
                       + "\"name\":\"name1\"," + "\"type\":\"PORTAL\"," + "\"layout\":"
                       + JsonUtils.toJsonString(new LayoutModel()) + "}" + "}");

      // Add navigation JSON for site1
      addJsonToZip(zos,
                   "site1/navigation.json",
                   "[" + "{" + "\"name\":\"overview\"," + "\"icon\":null," + "\"visibility\":\"DISPLAYED\","
                       + "\"pageReference\":\"portal_template::public::overview\"," + "\"labels\":{}," + "\"children\":[" + "{"
                       + "\"name\":\"actions\"," + "\"icon\":null," + "\"visibility\":\"DISPLAYED\","
                       + "\"pageReference\":\"portal_template::public::actions\"," + "\"labels\":{}," + "\"children\":[]" + "}"
                       + "]" + "}" + "]");

      // Add second site template under folder "site2"
      addJsonToZip(zos,
                   "site2/config.json",
                   "{\"names\":{\"en\":\"Test Page 2\"}," + "\"descriptions\":{\"en\":\"Desc 2\"}," + "\"siteDefinition\":{"
                       + "\"name\":\"name2\"," + "\"type\":\"PORTAL\"," + "\"layout\":"
                       + JsonUtils.toJsonString(new LayoutModel()) + "}" + "}");
    }
    return tempFile;
  }

  private void addJsonToZip(ZipOutputStream zos, String fileName, String jsonContent) throws IOException {
    ZipEntry entry = new ZipEntry(fileName);
    zos.putNextEntry(entry);
    zos.write(jsonContent.getBytes(StandardCharsets.UTF_8));
    zos.closeEntry();
  }
}

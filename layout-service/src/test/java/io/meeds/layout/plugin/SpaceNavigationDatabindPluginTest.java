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

import org.exoplatform.portal.mop.Utils;
import io.meeds.layout.service.PageExtensionDataService;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;
import org.exoplatform.portal.mop.page.PageKey;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import io.meeds.layout.model.LayoutModel;
import io.meeds.layout.service.NavigationLayoutService;
import io.meeds.layout.service.PageLayoutService;
import io.meeds.layout.service.PortletInstanceService;
import io.meeds.layout.util.JsonUtils;
import io.meeds.social.space.template.model.SpaceTemplate;
import io.meeds.social.space.template.service.SpaceTemplateService;
import org.apache.commons.lang3.tuple.Pair;
import org.exoplatform.portal.config.model.ApplicationState;
import org.exoplatform.portal.config.model.Page;
import org.exoplatform.portal.config.model.PortalConfig;
import org.exoplatform.portal.mop.SiteKey;
import org.exoplatform.portal.mop.navigation.NavigationContext;
import org.exoplatform.portal.mop.navigation.NodeContext;
import org.exoplatform.portal.mop.page.PageContext;
import org.exoplatform.portal.mop.service.DescriptionService;
import org.exoplatform.portal.mop.service.LayoutService;
import org.exoplatform.portal.mop.service.NavigationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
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

@SpringBootTest(classes = { SpaceNavigationDatabindPlugin.class, })
@ExtendWith(MockitoExtension.class)
class SpaceNavigationDatabindPluginTest {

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

  @Mock
  private Identity                      userIdentity;

  @MockitoBean
  protected DatabindService             databindService;

  @MockitoBean
  protected FileService                 fileService;

  @MockitoBean
  protected TranslationService          translationService;

  @MockitoBean
  protected SpaceTemplateService        spaceTemplateService;

  @MockitoBean
  protected AttachmentService           attachmentService;

  @MockitoBean
  LayoutService                         layoutService;

  @MockitoBean
  private NavigationService             navigationService;

  @MockitoBean
  DescriptionService                    descriptionService;

  @MockitoBean
  private NavigationLayoutService       navigationLayoutService;

  @MockitoBean
  private PageLayoutService             pageLayoutService;

  @MockitoBean
  private PageExtensionDataService      pageExtensionDataService;

  @MockitoBean
  PortletInstanceService                portletInstanceService;

  @MockitoBean
  protected UserACL                     userAcl;

  @MockitoBean
  private IdentityManager               identityManager;

  @Autowired
  private SpaceNavigationDatabindPlugin spaceNavigationDatabindPlugin;

  private record ImportedLink(String type, String link, String expected) {
  }

  @Test
  void getObjectType() {
    assertEquals(SpaceNavigationDatabindPlugin.OBJECT_TYPE, spaceNavigationDatabindPlugin.getObjectType());
  }

  @Test
  void canHandleDatabind() {
    assertTrue(spaceNavigationDatabindPlugin.canHandleDatabind("SpaceTemplate", "1"));
    assertFalse(spaceNavigationDatabindPlugin.canHandleDatabind("ObjectInstance", "1"));
  }

  @Test
  void serialize() throws IllegalAccessException {
    ZipOutputStream zipOutputStream = mock(ZipOutputStream.class);
    SpaceTemplate spaceTemplate = mock(SpaceTemplate.class);
    PortalConfig portalConfig = mock(PortalConfig.class);
    when(spaceTemplate.getLayout()).thenReturn("layout");
    when(spaceTemplateService.getSpaceTemplate(anyLong(),
                                               anyString(),
                                               any(Locale.class),
                                               anyBoolean())).thenReturn(spaceTemplate);
    when(layoutService.getPortalConfig(any(SiteKey.class))).thenReturn(portalConfig);

    spaceNavigationDatabindPlugin.serialize("1", zipOutputStream, "root");

    verify(spaceTemplateService, times(1)).getSpaceTemplate(anyLong(), anyString(), any(Locale.class), anyBoolean());

  }

  @Test
  @SneakyThrows
  void serializeKeepsTheDataAddOnsHoldAboutAPage() {
    SpaceTemplate spaceTemplate = mock(SpaceTemplate.class);
    when(spaceTemplate.getLayout()).thenReturn("layout");
    when(spaceTemplateService.getSpaceTemplate(anyLong(),
                                               anyString(),
                                               any(Locale.class),
                                               anyBoolean())).thenReturn(spaceTemplate);
    Page page = new Page("group_template", "layout", "home");
    when(layoutService.findPages(any(SiteKey.class))).thenReturn(List.of(new PageContext(page.getPageKey(),
                                                                                       Utils.toPageState(page))));
    lenient().when(layoutService.getPage(page.getPageKey())).thenReturn(page);
    when(pageExtensionDataService.exportData(page.getPageKey())).thenReturn(Map.of("files", "data"));

    ByteArrayOutputStream archive = new ByteArrayOutputStream();
    try (ZipOutputStream zipOutputStream = new ZipOutputStream(archive)) {
      spaceNavigationDatabindPlugin.serialize("1", zipOutputStream, "root");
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
    NodeContext<NodeContext<Object>> parentNode = mock(NodeContext.class);
    when(parentNode.getId()).thenReturn("85");
    when(navigationService.loadNode(any(SiteKey.class))).thenReturn(null).thenReturn(parentNode);
    doNothing().when(navigationService).saveNavigation(any(NavigationContext.class));

    SpaceTemplate spaceTemplate = mock(SpaceTemplate.class);
    when(spaceTemplate.getLayout()).thenReturn("layout");
    when(spaceTemplateService.getSpaceTemplate(anyLong())).thenReturn(spaceTemplate);

    // When
    CompletableFuture<Pair<DatabindReport, File>> futureReport =
                                                               spaceNavigationDatabindPlugin.deserialize(zipFile, null, "admin");

    DatabindReport report = futureReport.thenApply(Pair::getLeft).join();

    // Then
    assertNotNull(report);
    assertTrue(report.isSuccess());
    assertEquals(2, report.getProcessedItems().size());
  }

  /**
   * An archive exported by another instance names its containers and windows
   * by storage id: the import creates the pages from the content and
   * preferences the archive carries, copies no window stored on this instance
   * and hands the storage nothing it would refuse for an id.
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
    NodeContext<NodeContext<Object>> parentNode = mock(NodeContext.class);
    lenient().when(parentNode.getId()).thenReturn("85");
    when(navigationService.loadNode(any(SiteKey.class))).thenReturn(parentNode);
    SpaceTemplate spaceTemplate = mock(SpaceTemplate.class);
    when(spaceTemplate.getLayout()).thenReturn("layout");
    when(spaceTemplateService.getSpaceTemplate(anyLong())).thenReturn(spaceTemplate);
    // The window a storage id of the archive would name on this instance
    when(layoutService.load(any(ApplicationState.class))).thenReturn(ArchiveLayoutFixtures.storedPreferences());
    when(layoutService.getId(any(ApplicationState.class))).thenReturn("stored/Portlet");

    DatabindReport report = spaceNavigationDatabindPlugin.deserialize(zipFile, null, "admin").thenApply(Pair::getLeft).join();

    assertTrue(report.isSuccess());
    assertEquals(1, report.getProcessedItems().size());
    ArgumentCaptor<Page> publishedPage = ArgumentCaptor.forClass(Page.class);
    verify(pageLayoutService).updatePageLayout(anyString(), publishedPage.capture(), eq(true), eq("admin"));
    ArchiveLayoutFixtures.assertNoStoredElement(publishedPage.getValue());
    ArchiveLayoutFixtures.assertAcceptedByPublication(publishedPage.getValue());
    verify(pageExtensionDataService).importData(new PageKey(SiteKey.groupTemplate("layout"), "home"),
                                                Map.of("files", "data"),
                                                "admin");
    verify(layoutService, never()).load(any(ApplicationState.class));
  }

  private File createZipFileWithStorageIds() throws IOException {
    File tempFile = File.createTempFile("test", ".zip");
    try (FileOutputStream fos = new FileOutputStream(tempFile); ZipOutputStream zos = new ZipOutputStream(fos)) {
      addJsonToZip(zos, "space1/config.json", "{\"spaceTemplateId\":\"4\"}");
      addJsonToZip(zos,
                   "space1/pages/home.json",
                   "{\"extensionData\":{\"files\":\"data\"}," + ArchiveLayoutFixtures.page("group", "4", "home").trim().substring(1));
    }
    return tempFile;
  }

  @Test
  @SneakyThrows
  @SuppressWarnings("unchecked")
  void deserializeDropsALinkThatAPageDoesNotAccept() {
    File zipFile = createZipFileWithLinkPages();
    org.exoplatform.social.core.identity.model.Identity superUserIdentity =
                                                                          mock(org.exoplatform.social.core.identity.model.Identity.class);
    // The plugin keeps the identifier after its first import: read or not, by test order
    lenient().when(superUserIdentity.getId()).thenReturn("1");
    when(userAcl.getSuperUser()).thenReturn("root");
    when(identityManager.getOrCreateUserIdentity("root")).thenReturn(superUserIdentity);
    NodeContext<NodeContext<Object>> parentNode = mock(NodeContext.class);
    when(navigationService.loadNode(any(SiteKey.class))).thenReturn(parentNode);
    SpaceTemplate spaceTemplate = mock(SpaceTemplate.class);
    when(spaceTemplate.getLayout()).thenReturn("layout");
    when(spaceTemplateService.getSpaceTemplate(anyLong())).thenReturn(spaceTemplate);

    DatabindReport report = spaceNavigationDatabindPlugin.deserialize(zipFile, null, "admin").thenApply(Pair::getLeft).join();

    assertTrue(report.isSuccess());
    assertEquals(1, report.getProcessedItems().size());
    ArgumentCaptor<PageContext> saved = ArgumentCaptor.forClass(PageContext.class);
    verify(layoutService, times(IMPORTED_LINKS.size())).save(saved.capture());
    Map<String, String> savedLinks = new HashMap<>();
    saved.getAllValues().forEach(pageContext -> savedLinks.put(pageContext.getKey().getName(), pageContext.getState().getLink()));
    IMPORTED_LINKS.forEach((pageName, link) -> assertEquals(link.expected(), savedLinks.get(pageName), pageName));
  }

  private File createZipFileWithLinkPages() throws IOException {
    File tempFile = File.createTempFile("test", ".zip");
    try (FileOutputStream fos = new FileOutputStream(tempFile); ZipOutputStream zos = new ZipOutputStream(fos)) {
      addJsonToZip(zos, "space1/config.json", "{\"spaceTemplateId\":\"4\"" + "}");
      for (Map.Entry<String, ImportedLink> entry : IMPORTED_LINKS.entrySet()) {
        LayoutModel page = new LayoutModel();
        page.setName(entry.getKey());
        page.setType(entry.getValue().type());
        page.setOwnerType("group");
        page.setLink(entry.getValue().link());
        addJsonToZip(zos, "space1/pages/" + entry.getKey() + ".json", JsonUtils.toJsonString(page));
      }
    }
    return tempFile;
  }

  private File createZipFileWithTwoJsonFiles() throws IOException {
    File tempFile = File.createTempFile("test", ".zip");
    try (FileOutputStream fos = new FileOutputStream(tempFile); ZipOutputStream zos = new ZipOutputStream(fos)) {
      addJsonToZip(zos, "space1/config.json", "{\"spaceTemplateId\":\"4\"" + "}");

      // Add navigation JSON for spaceTemplate1
      addJsonToZip(zos,
                   "space1/navigation.json",
                   "[" + "{" + "\"name\":\"overview\"," + "\"icon\":null," + "\"visibility\":\"DISPLAYED\","
                       + "\"pageReference\":\"portal_template::public::overview\"," + "\"labels\":{}," + "\"children\":[" + "{"
                       + "\"name\":\"actions\"," + "\"icon\":null," + "\"visibility\":\"DISPLAYED\","
                       + "\"pageReference\":\"portal_template::public::actions\"," + "\"labels\":{}," + "\"children\":[]" + "}"
                       + "]" + "}" + "]");

      // Add second site template under folder "spaceTemplate2"
      addJsonToZip(zos, "site2/config.json", "{\"spaceTemplateId\":\"4\"" + "}");

    }
    return tempFile;
  }

  private void addJsonToZip(ZipOutputStream zos, String fileName, String jsonContent) throws IOException {
    ZipEntry entry = new ZipEntry(fileName);
    zos.putNextEntry(entry);
    zos.write(jsonContent.getBytes());
    zos.closeEntry();
  }
}

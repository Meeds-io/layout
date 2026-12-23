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

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import io.meeds.layout.model.*;
import io.meeds.layout.service.ContainerLayoutService;
import io.meeds.layout.service.PageLayoutService;
import io.meeds.layout.service.PortletInstanceService;
import io.meeds.layout.service.SectionTemplateService;
import io.meeds.layout.plugin.attachment.LayoutBackgroundAttachmentPlugin;
import io.meeds.layout.util.EntityMapper;
import io.meeds.layout.util.JsonUtils;
import org.apache.commons.lang3.tuple.Pair;
import org.exoplatform.commons.exception.ObjectNotFoundException;
import org.exoplatform.portal.config.model.Application;
import org.exoplatform.portal.config.model.ApplicationState;
import org.exoplatform.portal.config.model.Container;
import org.exoplatform.portal.config.model.Page;
import org.exoplatform.portal.mop.page.PageKey;
import org.exoplatform.portal.mop.service.LayoutService;
import org.exoplatform.social.core.identity.model.Identity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import org.exoplatform.commons.file.services.FileService;
import org.exoplatform.portal.config.UserACL;
import org.exoplatform.social.attachment.AttachmentService;
import org.exoplatform.social.attachment.model.ObjectAttachmentDetail;
import org.exoplatform.social.attachment.model.ObjectAttachmentList;
import org.exoplatform.social.core.manager.IdentityManager;

import io.meeds.social.databind.model.DatabindReport;
import io.meeds.social.databind.service.DatabindService;
import io.meeds.social.translation.service.TranslationService;

@SpringBootTest(classes = { SectionTemplateDatabindPlugin.class, })
@ExtendWith(MockitoExtension.class)
class SectionTemplateDatabindPluginTest {

  @MockitoBean
  private SectionTemplateService        sectionTemplateService;

  @MockitoBean
  private DatabindService               databindService;

  @MockitoBean
  private FileService                   fileService;

  @MockitoBean
  private TranslationService            translationService;

  @MockitoBean
  private AttachmentService             attachmentService;

  @MockitoBean
  private PortletInstanceService        portletInstanceService;

  @MockitoBean
  private LayoutService                 layoutService;

  @MockitoBean
  private PageLayoutService             pageLayoutService;

  @MockitoBean
  private ContainerLayoutService        containerLayoutService;

  @MockitoBean
  private UserACL                       userAcl;

  @MockitoBean
  private IdentityManager               identityManager;

  @Autowired
  private SectionTemplateDatabindPlugin sectionTemplateDatabindPlugin;

  @Test
  void getObjectType() {
    assertEquals(SectionTemplateDatabindPlugin.OBJECT_TYPE, sectionTemplateDatabindPlugin.getObjectType());
  }

  @Test
  void canHandleDatabind() {
    assertTrue(sectionTemplateDatabindPlugin.canHandleDatabind("SectionTemplate", "1"));
    assertFalse(sectionTemplateDatabindPlugin.canHandleDatabind("ObjectInstance", "1"));
  }

  @Test
  void serialize() throws ObjectNotFoundException {
    ZipOutputStream zipOutputStream = mock(ZipOutputStream.class);
    SectionTemplateDetail sectionTemplateDetail = mock(SectionTemplateDetail.class);
    when(sectionTemplateService.getSectionTemplate(anyLong(), any(Locale.class))).thenReturn(sectionTemplateDetail);
    when(sectionTemplateDetail.getContent()).thenReturn(JsonUtils.toJsonString(new LayoutModel()));

    sectionTemplateDatabindPlugin.serialize("1", zipOutputStream, "root");

    verify(sectionTemplateService, times(1)).getSectionTemplate(1L, Locale.getDefault());

  }

  @Test
  void deserialize() throws Exception {
    File zipFile = createZipFileWithTwoJsonFiles();

    Identity identity = mock(Identity.class);
    Page page = mock(Page.class);
    PageKey pageKey = mock(PageKey.class);
    when(userAcl.getSuperUser()).thenReturn("root");
    when(identityManager.getOrCreateUserIdentity(userAcl.getSuperUser())).thenReturn(identity);
    lenient().when(identity.getId()).thenReturn("29");
    when(sectionTemplateService.createSectionTemplate(any())).thenReturn(new SectionTemplate());
    when(layoutService.getPage(any(PageKey.class))).thenReturn(page);
    when(page.getPageKey()).thenReturn(pageKey);

    // When
    CompletableFuture<Pair<DatabindReport, File>> futureReport =
                                                               sectionTemplateDatabindPlugin.deserialize(zipFile, null, "admin");

    DatabindReport report = futureReport.thenApply(Pair::getLeft).join();

    // Then
    assertNotNull(report);
    assertTrue(report.isSuccess());
    assertEquals(2, report.getProcessedItems().size());

    verify(sectionTemplateService, times(2)).createSectionTemplate(any());
  }

  /**
   * A template names its windows by content and preferences. Whatever a
   * storage id of the template's content names on this instance, the export
   * does not read it: the preferences of that stored window are not exported.
   */
  @Test
  void serializeReadsNoStoredWindowNamedByTheTemplate() throws Exception {
    SectionTemplateDetail sectionTemplateDetail = mock(SectionTemplateDetail.class);
    when(sectionTemplateService.getSectionTemplate(anyLong(), any(Locale.class))).thenReturn(sectionTemplateDetail);
    when(sectionTemplateDetail.getContent()).thenReturn(ArchiveLayoutFixtures.templateContent());
    doAnswer(ArchiveLayoutFixtures.expandPreferencesFromStorage()).when(portletInstanceService)
                                                                  .expandPortletPreferences(any(Application.class),
                                                                                            any(PortletInstanceContext.class));
    ByteArrayOutputStream export = new ByteArrayOutputStream();

    try (ZipOutputStream zipOutputStream = new ZipOutputStream(export)) {
      sectionTemplateDatabindPlugin.serialize("1", zipOutputStream, "root");
    }

    ArchiveLayoutFixtures.assertExportedWithoutStoredPreferences(ArchiveLayoutFixtures.readLayout(export.toByteArray(),
                                                                                                 "/" + SectionTemplateDatabindPlugin.LAYOUT_JSON));
  }

  /**
   * An archive exported by another instance names its containers and windows
   * by storage id: the import builds the system page it publishes from the
   * content and preferences the archive carries, copies no window stored on
   * this instance and hands the storage nothing it would refuse for an id.
   */
  @Test
  void deserializeCopiesNoStoredWindowOfAnArchive() throws Exception {
    File zipFile = createZipFileWithStorageIds();
    Identity identity = mock(Identity.class);
    Page systemPage = new Page("portal", "global", "_sectionTemplateEditor");
    systemPage.setAccessPermissions(new String[] { "Everyone" });
    when(userAcl.getSuperUser()).thenReturn("root");
    when(identityManager.getOrCreateUserIdentity("root")).thenReturn(identity);
    lenient().when(identity.getId()).thenReturn("29");
    when(sectionTemplateService.createSectionTemplate(any())).thenReturn(new SectionTemplate());
    when(layoutService.getPage(any(PageKey.class))).thenReturn(systemPage);
    // The window a storage id of the archive would name on this instance
    when(layoutService.load(any(ApplicationState.class))).thenReturn(ArchiveLayoutFixtures.storedPreferences());
    when(layoutService.getId(any(ApplicationState.class))).thenReturn("stored/Portlet");

    DatabindReport report = sectionTemplateDatabindPlugin.deserialize(zipFile, null, "admin").thenApply(Pair::getLeft).join();

    assertTrue(report.isSuccess());
    assertEquals(1, report.getProcessedItems().size());
    ArgumentCaptor<Page> publishedPage = ArgumentCaptor.forClass(Page.class);
    verify(pageLayoutService).updatePageLayout(anyString(), publishedPage.capture(), eq(true), anyString());
    ArchiveLayoutFixtures.assertNoStoredElement(publishedPage.getValue());
    ArchiveLayoutFixtures.assertAcceptedByPublication(publishedPage.getValue());
    verify(layoutService, never()).load(any(ApplicationState.class));
  }

  /**
   * The system page copies the background image of the section it is given:
   * the stored section names that copy, and the file saved first is released.
   */
  @Test
  void storeSectionContentReleasesTheImageTheStoredSectionDoesNotName() {
    AtomicReference<String> imagesId = stubImageStorage();
    Page systemPage = systemPage();
    when(layoutService.getPage(any(PageKey.class))).thenReturn(systemPage)
                                                   .thenAnswer(invocation -> storedPage(COPY_OF_THE_SYSTEM_PAGE));

    String content = sectionTemplateDatabindPlugin.storeSectionContent(sectionWithAnEmbeddedImage());

    assertEquals(COPY_OF_THE_SYSTEM_PAGE, JsonUtils.fromJsonString(content, LayoutModel.class).getBackgroundImage());
    // Once before the image is saved, once to release it
    verify(attachmentService, times(2)).deleteAttachments(LayoutBackgroundAttachmentPlugin.OBJECT_TYPE, imagesId.get());
  }

  /**
   * When the stored section still names the file saved first, that file is
   * the image of the template: it is kept.
   */
  @Test
  void storeSectionContentKeepsTheImageTheStoredSectionNames() {
    AtomicReference<String> imagesId = stubImageStorage();
    Page systemPage = systemPage();
    when(layoutService.getPage(any(PageKey.class))).thenReturn(systemPage)
                                                   .thenAnswer(invocation -> storedPage(imageAddress(imagesId.get())));

    String content = sectionTemplateDatabindPlugin.storeSectionContent(sectionWithAnEmbeddedImage());

    assertEquals(imageAddress(imagesId.get()), JsonUtils.fromJsonString(content, LayoutModel.class).getBackgroundImage());
    // Before the image is saved only
    verify(attachmentService, times(1)).deleteAttachments(LayoutBackgroundAttachmentPlugin.OBJECT_TYPE, imagesId.get());
  }

  private static final String COPY_OF_THE_SYSTEM_PAGE = "/portal/rest/v1/social/attachments/containerBackground/12_34/56";

  private static String imageAddress(String imagesId) {
    return "/portal/rest/v1/social/attachments/" + LayoutBackgroundAttachmentPlugin.OBJECT_TYPE + "/" + imagesId + "/7";
  }

  /**
   * @return the id the images of the section are saved under, once saved
   */
  private AtomicReference<String> stubImageStorage() {
    Identity identity = mock(Identity.class);
    when(userAcl.getSuperUser()).thenReturn("root");
    when(identityManager.getOrCreateUserIdentity("root")).thenReturn(identity);
    lenient().when(identity.getId()).thenReturn("29");
    AtomicReference<String> imagesId = new AtomicReference<>();
    ObjectAttachmentDetail attachment = mock(ObjectAttachmentDetail.class);
    when(attachment.getId()).thenReturn("7");
    ObjectAttachmentList attachments = mock(ObjectAttachmentList.class);
    when(attachments.getAttachments()).thenReturn(List.of(attachment));
    when(attachmentService.getAttachments(anyString(), anyString())).thenAnswer(invocation -> {
      imagesId.set(invocation.getArgument(1));
      return attachments;
    });
    return imagesId;
  }

  private Page systemPage() {
    Page systemPage = new Page("portal", "global", "_sectionTemplateEditor");
    systemPage.setAccessPermissions(new String[] { "Everyone" });
    return systemPage;
  }

  private LayoutModel sectionWithAnEmbeddedImage() {
    LayoutModel section = new LayoutModel();
    section.setTemplate("FlexContainer");
    section.setBackgroundImage("aW1hZ2U=");
    return section;
  }

  /**
   * @return the system page as read back, its section naming its image
   */
  private Page storedPage(String backgroundImage) {
    LayoutModel section = new LayoutModel();
    section.setTemplate("FlexContainer");
    section.setBackgroundImage(backgroundImage);
    Container parent = new Container();
    parent.setChildren(new ArrayList<>(List.of(EntityMapper.toModelObject(section))));
    Page storedPage = systemPage();
    storedPage.setChildren(new ArrayList<>(List.of(parent)));
    return storedPage;
  }

  private File createZipFileWithStorageIds() throws IOException {
    File tempFile = File.createTempFile("test", ".zip");
    try (FileOutputStream fos = new FileOutputStream(tempFile); ZipOutputStream zos = new ZipOutputStream(fos)) {
      SectionTemplateDatabind config = new SectionTemplateDatabind();
      config.setContent("{\"template\":\"" + ArchiveLayoutFixtures.CONTAINER_TEMPLATE + "\",\"storageId\":\"700\"}");
      config.setNames(Map.of("en", "Test Section"));
      config.setDescriptions(Map.of("en", "Desc"));
      addJsonToZip(zos, "SectionTemplate_1/config.json", JsonUtils.toJsonString(config));
      addJsonToZip(zos, "SectionTemplate_1/layout.json", "{\"children\":" + ArchiveLayoutFixtures.WINDOWS + "}");
    }
    return tempFile;
  }

  private File createZipFileWithTwoJsonFiles() throws IOException {
    File tempFile = File.createTempFile("test", ".zip");
    try (FileOutputStream fos = new FileOutputStream(tempFile); ZipOutputStream zos = new ZipOutputStream(fos)) {
      SectionTemplateDatabind config1 = new SectionTemplateDatabind();
      config1.setContent(JsonUtils.toJsonString(new LayoutModel()));
      config1.setNames(Map.of("en", "Test Page 1"));
      config1.setDescriptions(Map.of("en", "Desc 1"));

      SectionTemplateDatabind config2 = new SectionTemplateDatabind();
      config2.setContent(JsonUtils.toJsonString(new LayoutModel()));
      config2.setNames(Map.of("en", "Test Page 2"));
      config2.setDescriptions(Map.of("en", "Desc 2"));

      addJsonToZip(zos, "SectionTemplate_1/config.json", JsonUtils.toJsonString(config1));
      addJsonToZip(zos, "SectionTemplate_1/layout.json", JsonUtils.toJsonString(new LayoutModel()));

      addJsonToZip(zos, "SectionTemplate_2/config.json", JsonUtils.toJsonString(config2));
      addJsonToZip(zos, "SectionTemplate_2/layout.json", JsonUtils.toJsonString(new LayoutModel()));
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

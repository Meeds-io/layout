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
package io.meeds.layout.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import org.apache.commons.codec.binary.Base64;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.exoplatform.commons.file.model.FileItem;
import org.exoplatform.commons.file.services.FileService;
import org.exoplatform.portal.config.UserACL;
import org.exoplatform.social.attachment.AttachmentService;
import org.exoplatform.social.attachment.model.UploadedAttachmentDetail;
import org.exoplatform.social.core.manager.IdentityManager;
import org.exoplatform.social.metadata.MetadataService;
import org.exoplatform.social.metadata.model.Metadata;
import org.exoplatform.social.metadata.model.MetadataItem;
import org.exoplatform.upload.UploadResource;

import io.meeds.layout.model.TopBarMenuCardImageFile;

/**
 * The uploads refused, the copies that fail part way, which the attachment
 * service only logs, and the images an archive leaves out. What a save leaves
 * in the database is {@link TopBarMenuCardImageStorageTest}'s.
 */
@ExtendWith(MockitoExtension.class)
class TopBarMenuCardImageServiceTest {

  private static final String             USER       = "john";

  private static final String             TYPE       = TopBarMenuCardImageService.OBJECT_TYPE;

  /** The stored images: files by object id */
  private final Map<String, List<String>> images     = new TreeMap<>();

  @Mock
  private AttachmentService               attachmentService;

  @Mock
  private MetadataService                 metadataService;

  @Mock
  private FileService                     fileService;

  @Mock
  private IdentityManager                 identityManager;

  @Mock
  private LayoutImageService              layoutImageService;

  @Mock
  private UserACL                         userAcl;

  @InjectMocks
  private TopBarMenuCardImageService      service;

  @BeforeEach
  void setUp() {
    lenient().when(metadataService.getMetadataItemsByMetadataTypeAndObjectIdPrefix(eq("attachments"), eq(TYPE), anyString()))
             .thenAnswer(invocation -> images.entrySet()
                                             .stream()
                                             .filter(entry -> entry.getKey().startsWith(invocation.getArgument(2)))
                                             .flatMap(entry -> entry.getValue().stream().map(file -> item(entry.getKey(), file)))
                                             .toList());
    lenient().when(attachmentService.getAttachmentFileIds(eq(TYPE), anyString()))
             .thenAnswer(invocation -> List.copyOf(images.getOrDefault(invocation.<String> getArgument(1), List.of())));
    lenient().doAnswer(invocation -> images.get(invocation.<String> getArgument(1)).remove(invocation.<String> getArgument(2)))
             .when(attachmentService)
             .deleteAttachment(eq(TYPE), anyString(), anyString());
    lenient().doAnswer(invocation -> {
      String source = images.get(invocation.<String> getArgument(1)).get(0);
      if (!source.equals("unreadable")) {
        put(invocation.getArgument(3), "copy of " + source);
      }
      return null;
    }).when(attachmentService).copyAttachments(eq(TYPE), anyString(), eq(TYPE), anyString(), eq(null), eq(9l));
  }

  @Test
  void refusesAnUploadTheUserDidNotStageAndAPageNameThatIsNotOne() {
    lenient().when(layoutImageService.isConsumable("mine", USER, TopBarMenuCardImageService.MAX_IMAGE_SIZE)).thenReturn(true);
    assertDoesNotThrow(() -> service.checkUploads(Map.of("solutions", "mine", "offers", ""), USER));
    for (Map<String, String> refused : List.of(Map.of("solutions", "theirs"),
                                               Map.of(" ", "mine"),
                                               Map.of("a/b", "mine"),
                                               Map.of("a".repeat(201), "mine"))) {
      assertEquals(TopBarMenuCardImageService.IMAGE_REFUSED,
                   assertThrows(IllegalArgumentException.class, () -> service.checkUploads(refused, USER)).getMessage());
    }
  }

  @Test
  void copiesTheImagesOfTheSiteAndOfNoOther() {
    put("5:menu:solutions", "a");
    put("55:menu:solutions", "other site");
    service.copySiteImages(5l, 8l);
    assertEquals(List.of("copy of a"), images.get("8:menu:solutions"));
    assertEquals(Set.of("5:menu:solutions", "55:menu:solutions", "8:menu:solutions"), images.keySet());
  }

  @Test
  void leavesNoCopyWhenOneOfThemFails() {
    put("5:menu:offers", "a");
    put("5:menu:solutions", "unreadable");
    assertThrows(IllegalStateException.class, () -> service.copySiteImages(5l, 8l));
    assertEquals(List.of(), images.get("8:menu:offers"));
    assertEquals(List.of("a"), images.get("5:menu:offers"));
  }

  @Test
  void keepsEveryImageOnlineWhenOneOfTheDraftsIsNotCopied() {
    put("5:menu:offers", "online");
    put("5:menu:product", "online too");
    put("8:menu:offers", "new");
    put("8:menu:solutions", "unreadable");
    assertThrows(IllegalStateException.class, () -> service.publishImages(8l, 5l, Set.of("menu")));
    assertEquals(List.of("online"), images.get("5:menu:offers"));
    assertEquals(List.of("online too"), images.get("5:menu:product"));
  }

  @Test
  void removesFromTheSiteTheImagesOfAMenuItNoLongerHolds() {
    put("5:gone:offers", "online");
    put("8:gone:offers", "copied");
    put("8:menu:offers", "new");
    service.publishImages(8l, 5l, Set.of("menu"));
    assertEquals(List.of(), images.get("5:gone:offers"));
    assertEquals(List.of("copy of new"), images.get("5:menu:offers"));
  }

  @Test
  void deletesTheImagesOfTheRemovedSiteAndOfNoOther() {
    put("5:menu:solutions", "a");
    put("55:menu:solutions", "b");
    service.deleteSiteImages(5l);
    assertEquals(List.of(), images.get("5:menu:solutions"));
    assertEquals(List.of("b"), images.get("55:menu:solutions"));
  }

  @Test
  void exportsTheNewestImageOfEachCardAndLeavesOutTheOnesItCantRead() throws Exception {
    put("5:menu:solutions", "1");
    put("5:menu:solutions", "2");
    put("5:menu:offers", "3");
    put("5:menu:product", "4");
    put("5:menu:pricing", "unreadable");
    put("55:menu:solutions", "6");
    when(fileService.getFile(2l)).thenReturn(file("image/webp", "newest"));
    when(fileService.getFile(3l)).thenReturn(null);
    when(fileService.getFile(4l)).thenReturn(file("image/png", null));
    assertEquals(List.of(imageFile("solutions", "image/webp", "newest")), service.exportSiteImages(5l));
  }

  @Test
  void importsEachCardsImageOnceAndGoesOnAfterOneThatIsNotSaved() throws Exception {
    List<File> files = new ArrayList<>();
    doAnswer(invocation -> {
      UploadResource resource = invocation.<UploadedAttachmentDetail> getArgument(0).getUploadedResource();
      File file = new File(resource.getStoreLocation());
      files.add(file);
      if (invocation.<String> getArgument(2).endsWith("offers")) {
        throw new IOException("not saved");
      }
      put(invocation.getArgument(2), resource.getFileName() + " " + resource.getMimeType() + " " + Files.readString(file.toPath()));
      return null;
    }).when(attachmentService).saveAttachment(any(), eq(TYPE), anyString(), eq(null), eq(9l));

    service.importSiteImages(5l,
                             List.of(imageFile("offers", "image/png", "a"),
                                     imageFile("solutions", "image/jpeg", "b"),
                                     imageFile("solutions", "image/png", "c")),
                             9l);

    assertEquals(Map.of("5:menu:solutions", List.of("card-image.jpeg image/jpeg b")), images);
    // the images' temporary files don't stay on the server, saved or not
    assertEquals(List.of(false, false), files.stream().map(File::exists).toList());
  }

  @Test
  void importsNoImageTheDrawerWouldRefuse() {
    List<TopBarMenuCardImageFile> refused = new ArrayList<>();
    refused.add(null);
    refused.add(imageFile("solutions", "image/svg+xml", "a"));
    refused.add(imageFile("solutions", null, "a"));
    refused.add(imageFile("solutions", "image/png", ""));
    refused.add(imageFile("solutions", "image/png", "a".repeat((int) TopBarMenuCardImageService.MAX_IMAGE_SIZE + 1)));
    refused.add(imageFile("a/b", "image/png", "a"));
    refused.add(new TopBarMenuCardImageFile("menu:x", "solutions", "image/png", "YQ=="));
    // not one character of Base64
    refused.add(new TopBarMenuCardImageFile("menu", "solutions", "image/png", "!!"));

    service.importSiteImages(5l, refused, 9l);
    service.importSiteImages(5l, null, 9l);

    verifyNoInteractions(attachmentService);
  }

  private static TopBarMenuCardImageFile imageFile(String pageName, String mimeType, String content) {
    return new TopBarMenuCardImageFile("menu", pageName, mimeType, Base64.encodeBase64String(content.getBytes()));
  }

  private static FileItem file(String mimeType, String content) throws Exception {
    return new FileItem(1l,
                        "image",
                        mimeType,
                        "attachments",
                        1l,
                        new Date(),
                        USER,
                        false,
                        content == null ? null : new ByteArrayInputStream(content.getBytes()));
  }

  private void put(String objectId, String file) {
    images.computeIfAbsent(objectId, key -> new ArrayList<>()).add(file);
  }

  private static MetadataItem item(String objectId, String file) {
    Metadata metadata = new Metadata();
    metadata.setName(file);
    MetadataItem item = new MetadataItem();
    item.setMetadata(metadata);
    item.setObjectId(objectId);
    item.setCreatorId(9l);
    return item;
  }

}

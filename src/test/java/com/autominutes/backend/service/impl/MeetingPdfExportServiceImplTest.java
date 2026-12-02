package com.autominutes.backend.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.autominutes.backend.dto.AIResultDTO;
import com.autominutes.backend.dto.ActionItemDTO;
import com.autominutes.backend.dto.AttendeeDTO;
import com.autominutes.backend.dto.MeetingDTO;
import com.autominutes.backend.dto.TranscriptDTO;
import com.autominutes.backend.entity.ActionItemStatus;
import com.autominutes.backend.entity.ProcessingStatus;
import com.autominutes.backend.exception.ResourceNotFoundException;
import com.autominutes.backend.service.MeetingPdfExportService.ExportedPdf;
import com.autominutes.backend.service.MeetingService;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class MeetingPdfExportServiceImplTest {

  @Mock private MeetingService meetingService;

  @InjectMocks private MeetingPdfExportServiceImpl pdfExportService;

  @Test
  void exportMeetingToPdf_throwsWhenMeetingNotFound() {
    when(meetingService.getMeetingById(99L)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> pdfExportService.exportMeetingToPdf(99L))
        .isInstanceOf(ResourceNotFoundException.class);
  }

  @Test
  void exportMeetingToPdf_generatesValidPdfWithLatestAiResultAndDiacritics() throws Exception {
    AIResultDTO olderResult =
        new AIResultDTO(
            1L,
            "Old summary that should not appear",
            "Old detailed summary",
            "Old decisions",
            "Old follow up",
            List.of());

    AIResultDTO latestResult =
        new AIResultDTO(
            2L,
            "Rezumat săptămânal: lansare pregătită.",
            "Discuție detaliată despre arhitectură și performanță.",
            "Migrăm baza de date vineri.",
            "Verificăm backup-ul înainte de deploy.",
            List.of(
                new ActionItemDTO(
                    10L,
                    "Configurează pipeline-ul CI",
                    "Ana Popescu",
                    LocalDate.of(2026, 12, 10),
                    ActionItemStatus.IN_PROGRESS),
                new ActionItemDTO(
                    11L, "Actualizează documentația", null, null, ActionItemStatus.OPEN)));

    TranscriptDTO transcript =
        new TranscriptDTO(
            5L, "Full transcript text", LocalDateTime.now(), List.of(olderResult, latestResult));

    MeetingDTO meeting =
        new MeetingDTO(
            1L,
            "Ședință Planificare Q4!",
            "Discuții despre obiectivele trimestriale.",
            LocalDateTime.of(2026, 12, 2, 10, 30),
            ProcessingStatus.DONE,
            transcript,
            List.of(
                new AttendeeDTO(1L, "Ana Popescu", "ana@example.com", "Tech Lead"),
                new AttendeeDTO(2L, "Ion Ionescu", "ion@example.com", null)));

    when(meetingService.getMeetingById(1L)).thenReturn(Optional.of(meeting));

    ExportedPdf result = pdfExportService.exportMeetingToPdf(1L);

    assertThat(result.filename()).isEqualTo("sedinta-planificare-q4-minutes.pdf");
    assertThat(result.content()).isNotEmpty();
    assertThat(new String(result.content(), 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");

    try (PdfReader reader = new PdfReader(result.content())) {
      assertThat(reader.getNumberOfPages()).isGreaterThanOrEqualTo(1);
      String text = new PdfTextExtractor(reader).getTextFromPage(1);

      assertThat(text).contains("Ședință Planificare Q4!");
      assertThat(text).contains("Ana Popescu");
      assertThat(text).contains("Rezumat săptămânal: lansare pregătită.");
      assertThat(text).contains("Migrăm baza de date vineri.");
      assertThat(text).contains("Configurează pipeline-ul CI");
      assertThat(text).contains("Unassigned");
      assertThat(text).doesNotContain("Old summary that should not appear");
    }
  }

  @Test
  void exportMeetingToPdf_handlesMeetingWithoutTranscriptOrAttendees() throws Exception {
    MeetingDTO meeting =
        new MeetingDTO(
            7L,
            "Quick Sync",
            null,
            LocalDateTime.of(2026, 12, 3, 9, 0),
            ProcessingStatus.PENDING,
            null,
            List.of());

    when(meetingService.getMeetingById(7L)).thenReturn(Optional.of(meeting));

    ExportedPdf result = pdfExportService.exportMeetingToPdf(7L);

    assertThat(result.filename()).isEqualTo("quick-sync-minutes.pdf");
    try (PdfReader reader = new PdfReader(result.content())) {
      String text = new PdfTextExtractor(reader).getTextFromPage(1);
      assertThat(text).contains("Quick Sync");
      assertThat(text).contains("No attendees recorded for this meeting.");
      assertThat(text).contains("No transcript or AI results are available");
    }
  }
}

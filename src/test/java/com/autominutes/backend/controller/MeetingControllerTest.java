package com.autominutes.backend.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.autominutes.backend.dto.MeetingCreateRequestDTO;
import com.autominutes.backend.dto.MeetingDTO;
import com.autominutes.backend.dto.MeetingSummaryDTO;
import com.autominutes.backend.dto.MeetingUpdateRequestDTO;
import com.autominutes.backend.entity.ProcessingStatus;
import com.autominutes.backend.exception.ResourceNotFoundException;
import com.autominutes.backend.service.MeetingPdfExportService;
import com.autominutes.backend.service.MeetingService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(MeetingController.class)
class MeetingControllerTest {

  @Autowired private MockMvc mockMvc;
  private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());

  @MockitoBean private MeetingService meetingService;
  @MockitoBean private MeetingPdfExportService meetingPdfExportService;

  @Test
  void getAllMeetings_returnsList() throws Exception {
    MeetingSummaryDTO summary =
        new MeetingSummaryDTO(
            1L,
            "Sprint Planning",
            LocalDateTime.of(2026, 7, 1, 10, 0),
            ProcessingStatus.PENDING,
            2);
    when(meetingService.getAllMeetings()).thenReturn(List.of(summary));

    mockMvc
        .perform(get("/api/meetings"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].id").value(1))
        .andExpect(jsonPath("$[0].title").value("Sprint Planning"))
        .andExpect(jsonPath("$[0].attendeeCount").value(2));
  }

  @Test
  void getMeetingById_returns200WhenFound() throws Exception {
    MeetingDTO dto =
        new MeetingDTO(
            1L,
            "Sprint Planning",
            "desc",
            LocalDateTime.now(),
            ProcessingStatus.PENDING,
            null,
            List.of());
    when(meetingService.getMeetingById(1L)).thenReturn(Optional.of(dto));

    mockMvc
        .perform(get("/api/meetings/1"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.title").value("Sprint Planning"));
  }

  @Test
  void getMeetingById_returns404WhenMissing() throws Exception {
    when(meetingService.getMeetingById(99L)).thenReturn(Optional.empty());

    mockMvc
        .perform(get("/api/meetings/99"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.status").value(404));
  }

  @Test
  void createMeeting_returns201WhenValid() throws Exception {
    MeetingCreateRequestDTO request =
        new MeetingCreateRequestDTO("Title", "Desc", LocalDateTime.now());
    MeetingDTO dto =
        new MeetingDTO(
            1L, "Title", "Desc", LocalDateTime.now(), ProcessingStatus.PENDING, null, List.of());
    when(meetingService.createMeeting(any(MeetingCreateRequestDTO.class))).thenReturn(dto);

    mockMvc
        .perform(
            post("/api/meetings")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.id").value(1));
  }

  @Test
  void createMeeting_returns400WhenTitleBlank() throws Exception {
    MeetingCreateRequestDTO request = new MeetingCreateRequestDTO("", "Desc", LocalDateTime.now());

    mockMvc
        .perform(
            post("/api/meetings")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
        .andExpect(status().isBadRequest());
  }

  @Test
  void createMeeting_returns400WhenDateMissing() throws Exception {
    MeetingCreateRequestDTO request = new MeetingCreateRequestDTO("Title", "Desc", null);

    mockMvc
        .perform(
            post("/api/meetings")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
        .andExpect(status().isBadRequest());
  }

  @Test
  void updateMeeting_returns200() throws Exception {
    MeetingUpdateRequestDTO request = new MeetingUpdateRequestDTO("New title", null, null, null);
    MeetingDTO dto =
        new MeetingDTO(
            1L,
            "New title",
            "Desc",
            LocalDateTime.now(),
            ProcessingStatus.PENDING,
            null,
            List.of());
    when(meetingService.updateMeeting(eq(1L), any(MeetingUpdateRequestDTO.class))).thenReturn(dto);

    mockMvc
        .perform(
            patch("/api/meetings/1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.title").value("New title"));
  }

  @Test
  void updateMeeting_returns404WhenServiceThrows() throws Exception {
    MeetingUpdateRequestDTO request = new MeetingUpdateRequestDTO("New title", null, null, null);
    when(meetingService.updateMeeting(eq(99L), any(MeetingUpdateRequestDTO.class)))
        .thenThrow(ResourceNotFoundException.forMeeting(99L));

    mockMvc
        .perform(
            patch("/api/meetings/99")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
        .andExpect(status().isNotFound());
  }

  @Test
  void deleteMeeting_returns204() throws Exception {
    mockMvc.perform(delete("/api/meetings/1")).andExpect(status().isNoContent());

    verify(meetingService).deleteMeeting(1L);
  }

  @Test
  void deleteMeeting_returns404WhenMissing() throws Exception {
    org.mockito.Mockito.doThrow(ResourceNotFoundException.forMeeting(99L))
        .when(meetingService)
        .deleteMeeting(99L);

    mockMvc.perform(delete("/api/meetings/99")).andExpect(status().isNotFound());
  }

  @Test
  void getMeetingById_returns400OnNonNumericId() throws Exception {
    mockMvc.perform(get("/api/meetings/not-a-number")).andExpect(status().isBadRequest());
  }

  @Test
  void exportMeetingPdf_returnsPdfBytesAndHeaders() throws Exception {
    byte[] pdfBytes = "%PDF-1.4 mock".getBytes();
    when(meetingPdfExportService.exportMeetingToPdf(1L))
        .thenReturn(
            new MeetingPdfExportService.ExportedPdf(pdfBytes, "sprint-planning-minutes.pdf"));

    mockMvc
        .perform(get("/api/meetings/1/export/pdf"))
        .andExpect(status().isOk())
        .andExpect(content().contentType(MediaType.APPLICATION_PDF))
        .andExpect(
            header()
                .string(
                    HttpHeaders.CONTENT_DISPOSITION,
                    "attachment; filename=\"sprint-planning-minutes.pdf\""))
        .andExpect(content().bytes(pdfBytes));
  }

  @Test
  void exportMeetingPdf_returns404WhenMissing() throws Exception {
    when(meetingPdfExportService.exportMeetingToPdf(99L))
        .thenThrow(ResourceNotFoundException.forMeeting(99L));

    mockMvc.perform(get("/api/meetings/99/export/pdf")).andExpect(status().isNotFound());
  }
}

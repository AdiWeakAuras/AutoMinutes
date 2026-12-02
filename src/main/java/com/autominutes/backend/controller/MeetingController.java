package com.autominutes.backend.controller;

import com.autominutes.backend.dto.MeetingCreateRequestDTO;
import com.autominutes.backend.dto.MeetingDTO;
import com.autominutes.backend.dto.MeetingSummaryDTO;
import com.autominutes.backend.dto.MeetingUpdateRequestDTO;
import com.autominutes.backend.exception.ResourceNotFoundException;
import com.autominutes.backend.service.MeetingPdfExportService;
import com.autominutes.backend.service.MeetingService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/meetings")
public class MeetingController {

  private final MeetingService meetingService;
  private final MeetingPdfExportService meetingPdfExportService;

  public MeetingController(
      MeetingService meetingService, MeetingPdfExportService meetingPdfExportService) {
    this.meetingService = meetingService;
    this.meetingPdfExportService = meetingPdfExportService;
  }

  @GetMapping
  public List<MeetingSummaryDTO> getAllMeetings() {
    return meetingService.getAllMeetings();
  }

  @GetMapping("/{id}")
  public MeetingDTO getMeetingById(@PathVariable Long id) {
    return meetingService
        .getMeetingById(id)
        .orElseThrow(() -> ResourceNotFoundException.forMeeting(id));
  }

  @GetMapping(value = "/{id}/export/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
  public ResponseEntity<byte[]> exportMeetingPdf(@PathVariable Long id) {
    MeetingPdfExportService.ExportedPdf exported = meetingPdfExportService.exportMeetingToPdf(id);
    HttpHeaders headers = new HttpHeaders();
    headers.setContentType(MediaType.APPLICATION_PDF);
    headers.setContentDisposition(
        ContentDisposition.attachment().filename(exported.filename()).build());
    return new ResponseEntity<>(exported.content(), headers, HttpStatus.OK);
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public MeetingDTO createMeeting(@Valid @RequestBody MeetingCreateRequestDTO request) {
    return meetingService.createMeeting(request);
  }

  @PatchMapping("/{id}")
  public MeetingDTO updateMeeting(
      @PathVariable Long id, @Valid @RequestBody MeetingUpdateRequestDTO request) {
    return meetingService.updateMeeting(id, request);
  }

  @DeleteMapping("/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void deleteMeeting(@PathVariable Long id) {
    meetingService.deleteMeeting(id);
  }
}

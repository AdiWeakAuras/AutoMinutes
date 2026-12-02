package com.autominutes.backend.service;

/** Service for exporting meeting details, AI minutes, and action items to PDF. */
public interface MeetingPdfExportService {

  /**
   * Generates a PDF report containing the meeting details, attendees, latest AI summary/decisions,
   * and action items.
   *
   * @param meetingId the id of the meeting to export
   * @return the generated PDF bytes together with a sanitized download filename
   * @throws com.autominutes.backend.exception.ResourceNotFoundException if no meeting exists with
   *     this id
   */
  ExportedPdf exportMeetingToPdf(Long meetingId);

  record ExportedPdf(byte[] content, String filename) {}
}

package com.autominutes.backend.service.impl;

import com.autominutes.backend.dto.AIResultDTO;
import com.autominutes.backend.dto.ActionItemDTO;
import com.autominutes.backend.dto.AttendeeDTO;
import com.autominutes.backend.dto.MeetingDTO;
import com.autominutes.backend.dto.TranscriptDTO;
import com.autominutes.backend.entity.ActionItemStatus;
import com.autominutes.backend.exception.ResourceNotFoundException;
import com.autominutes.backend.service.MeetingPdfExportService;
import com.autominutes.backend.service.MeetingService;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.ColumnText;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfPageEventHelper;
import com.lowagie.text.pdf.PdfWriter;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.text.Normalizer;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class MeetingPdfExportServiceImpl implements MeetingPdfExportService {

  private static final String FONT_REGULAR = "liberation/LiberationSans-Regular.ttf";
  private static final String FONT_BOLD = "liberation/LiberationSans-Bold.ttf";
  private static final String FONT_ITALIC = "liberation/LiberationSans-Italic.ttf";

  private static final Color BRAND_PURPLE = new Color(124, 58, 237);
  private static final Color BRAND_PURPLE_LIGHT = new Color(245, 243, 255);
  private static final Color TEXT_PRIMARY = new Color(17, 24, 39);
  private static final Color TEXT_SECONDARY = new Color(75, 85, 99);
  private static final Color TEXT_MUTED = new Color(107, 114, 128);
  private static final Color BORDER_GRAY = new Color(229, 231, 235);
  private static final Color ROW_ALT_BG = new Color(249, 250, 251);

  private static final DateTimeFormatter MEETING_DATE_FMT =
      DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm", Locale.ENGLISH);
  private static final DateTimeFormatter GENERATED_FMT =
      DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

  private final MeetingService meetingService;

  public MeetingPdfExportServiceImpl(MeetingService meetingService) {
    this.meetingService = meetingService;
  }

  @Override
  public ExportedPdf exportMeetingToPdf(Long meetingId) {
    MeetingDTO meeting =
        meetingService
            .getMeetingById(meetingId)
            .orElseThrow(() -> ResourceNotFoundException.forMeeting(meetingId));

    try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      PdfFonts fonts = PdfFonts.load();
      Document document = new Document(PageSize.A4, 42, 42, 42, 52);
      PdfWriter writer = PdfWriter.getInstance(document, out);
      writer.setPageEvent(new FooterPageEvent(fonts.footer(), LocalDateTime.now()));

      document.open();
      document.addTitle(meeting.title() + " - AutoMinutes");
      document.addCreator("AutoMinutes");

      addHeader(document, meeting, fonts);
      addAttendeesSection(document, meeting.attendees(), fonts);

      AIResultDTO latestResult = resolveLatestAiResult(meeting.transcript());
      if (latestResult != null) {
        addAiMinutesSection(document, latestResult, fonts);
        addActionItemsSection(document, latestResult.actionItems(), fonts);
      } else {
        addNoAiResultsNotice(document, meeting.transcript() != null, fonts);
      }

      document.close();
      return new ExportedPdf(out.toByteArray(), buildExportFilename(meeting));
    } catch (DocumentException | IOException ex) {
      throw new IllegalStateException("Failed to generate PDF for meeting " + meetingId, ex);
    }
  }

  private String buildExportFilename(MeetingDTO meeting) {
    String normalized =
        Normalizer.normalize(meeting.title() == null ? "" : meeting.title(), Normalizer.Form.NFD)
            .replaceAll("\\p{M}+", "")
            .toLowerCase(Locale.ROOT)
            .replaceAll("[^a-z0-9]+", "-")
            .replaceAll("^-+|-+$", "");

    if (normalized.length() > 60) {
      normalized = normalized.substring(0, 60).replaceAll("-+$", "");
    }
    if (normalized.isEmpty()) {
      normalized = "meeting-" + meeting.id();
    }
    return normalized + "-minutes.pdf";
  }

  private void addHeader(Document document, MeetingDTO meeting, PdfFonts fonts)
      throws DocumentException {
    Paragraph brand = new Paragraph("AUTOMINUTES  ·  MEETING MINUTES", fonts.eyebrow());
    brand.setSpacingAfter(4f);
    document.add(brand);

    Paragraph title = new Paragraph(meeting.title(), fonts.title());
    title.setSpacingAfter(6f);
    document.add(title);

    String dateText =
        meeting.meetingDate() != null ? meeting.meetingDate().format(MEETING_DATE_FMT) : "—";
    int attendeeCount = meeting.attendees() != null ? meeting.attendees().size() : 0;
    String statusText =
        meeting.processingStatus() != null ? meeting.processingStatus().name() : "UNKNOWN";

    Paragraph meta =
        new Paragraph(
            String.format(
                "Date: %s   |   Status: %s   |   Attendees: %d",
                dateText, statusText, attendeeCount),
            fonts.meta());
    meta.setSpacingAfter(
        meeting.description() != null && !meeting.description().isBlank() ? 8f : 12f);
    document.add(meta);

    if (meeting.description() != null && !meeting.description().isBlank()) {
      Paragraph description = new Paragraph(meeting.description().trim(), fonts.bodySecondary());
      description.setLeading(15f);
      description.setSpacingAfter(12f);
      document.add(description);
    }

    PdfPTable divider = new PdfPTable(1);
    divider.setWidthPercentage(100);
    divider.setSpacingAfter(14f);
    PdfPCell lineCell = new PdfPCell();
    lineCell.setBorder(Rectangle.BOTTOM);
    lineCell.setBorderColorBottom(BORDER_GRAY);
    lineCell.setBorderWidthBottom(1.2f);
    lineCell.setFixedHeight(2f);
    divider.addCell(lineCell);
    document.add(divider);
  }

  private void addAttendeesSection(Document document, List<AttendeeDTO> attendees, PdfFonts fonts)
      throws DocumentException {
    addSectionHeading(document, "Attendees", fonts);

    if (attendees == null || attendees.isEmpty()) {
      Paragraph empty =
          new Paragraph("No attendees recorded for this meeting.", fonts.mutedItalic());
      empty.setSpacingAfter(14f);
      document.add(empty);
      return;
    }

    PdfPTable table = new PdfPTable(new float[] {3.2f, 2.4f, 3.4f});
    table.setWidthPercentage(100);
    table.setSpacingAfter(16f);

    addTableHeaderCell(table, "Name", fonts);
    addTableHeaderCell(table, "Role", fonts);
    addTableHeaderCell(table, "Email", fonts);

    for (int i = 0; i < attendees.size(); i++) {
      AttendeeDTO attendee = attendees.get(i);
      Color bg = (i % 2 == 1) ? ROW_ALT_BG : Color.WHITE;
      addTableBodyCell(table, safeValue(attendee.name()), fonts.bodyBold(), bg);
      addTableBodyCell(table, safeValue(attendee.role()), fonts.bodySecondary(), bg);
      addTableBodyCell(table, safeValue(attendee.email()), fonts.bodySecondary(), bg);
    }

    document.add(table);
  }

  private void addAiMinutesSection(Document document, AIResultDTO aiResult, PdfFonts fonts)
      throws DocumentException {
    addSectionHeading(document, "AI Meeting Minutes", fonts);

    addTextBlock(document, "Summary", aiResult.summary(), fonts);
    addTextBlock(document, "Decisions", aiResult.decisions(), fonts);
    addTextBlock(document, "Follow-up Notes", aiResult.followUpNotes(), fonts);
    addTextBlock(document, "Detailed Summary", aiResult.detailedSummary(), fonts);
  }

  private void addTextBlock(Document document, String label, String content, PdfFonts fonts)
      throws DocumentException {
    PdfPTable box = new PdfPTable(1);
    box.setWidthPercentage(100);
    box.setSpacingAfter(10f);
    box.setKeepTogether(true);

    PdfPCell cell = new PdfPCell();
    cell.setPadding(10f);
    cell.setBackgroundColor(ROW_ALT_BG);
    cell.setBorderColor(BORDER_GRAY);
    cell.setBorderWidth(0.75f);
    cell.setBorderColorLeft(BRAND_PURPLE);
    cell.setBorderWidthLeft(2.5f);

    Paragraph title = new Paragraph(label, fonts.blockLabel());
    title.setSpacingAfter(4f);
    cell.addElement(title);

    String text = (content == null || content.isBlank()) ? "—" : content.trim();
    Paragraph body = new Paragraph(text, fonts.body());
    body.setLeading(14.5f);
    cell.addElement(body);

    box.addCell(cell);
    document.add(box);
  }

  private void addActionItemsSection(
      Document document, List<ActionItemDTO> actionItems, PdfFonts fonts) throws DocumentException {
    int count = actionItems == null ? 0 : actionItems.size();
    addSectionHeading(document, "Action Items (" + count + ")", fonts);

    if (actionItems == null || actionItems.isEmpty()) {
      Paragraph empty = new Paragraph("No action items generated.", fonts.mutedItalic());
      empty.setSpacingAfter(12f);
      document.add(empty);
      return;
    }

    PdfPTable table = new PdfPTable(new float[] {0.7f, 4.5f, 2.0f, 1.5f, 1.3f});
    table.setWidthPercentage(100);
    table.setHeaderRows(1);
    table.setSpacingAfter(14f);

    addTableHeaderCell(table, "#", fonts);
    addTableHeaderCell(table, "Description", fonts);
    addTableHeaderCell(table, "Assignee", fonts);
    addTableHeaderCell(table, "Deadline", fonts);
    addTableHeaderCell(table, "Status", fonts);

    for (int i = 0; i < actionItems.size(); i++) {
      ActionItemDTO item = actionItems.get(i);
      Color bg = (i % 2 == 1) ? ROW_ALT_BG : Color.WHITE;

      addTableBodyCell(table, String.valueOf(i + 1), fonts.meta(), bg);
      addTableBodyCell(table, safeValue(item.description()), fonts.body(), bg);
      addTableBodyCell(
          table,
          item.proposedAssignee() == null || item.proposedAssignee().isBlank()
              ? "Unassigned"
              : item.proposedAssignee().trim(),
          fonts.bodySecondary(),
          bg);
      addTableBodyCell(
          table,
          item.deadline() != null ? item.deadline().toString() : "—",
          fonts.bodySecondary(),
          bg);
      addTableBodyCell(table, formatStatus(item.status()), fonts.statusFont(item.status()), bg);
    }

    document.add(table);
  }

  private void addNoAiResultsNotice(Document document, boolean hasTranscript, PdfFonts fonts)
      throws DocumentException {
    addSectionHeading(document, "AI Meeting Minutes", fonts);

    PdfPTable notice = new PdfPTable(1);
    notice.setWidthPercentage(100);
    notice.setSpacingAfter(12f);

    PdfPCell cell = new PdfPCell();
    cell.setPadding(12f);
    cell.setBackgroundColor(BRAND_PURPLE_LIGHT);
    cell.setBorderColor(BRAND_PURPLE);
    cell.setBorderWidth(0.75f);

    String message =
        hasTranscript
            ? "A transcript has been uploaded, but AI processing has not produced results yet."
            : "No transcript or AI results are available for this meeting yet.";
    cell.addElement(new Paragraph(message, fonts.bodySecondary()));
    notice.addCell(cell);
    document.add(notice);
  }

  private void addSectionHeading(Document document, String text, PdfFonts fonts)
      throws DocumentException {
    Paragraph heading = new Paragraph(text, fonts.sectionHeading());
    heading.setSpacingBefore(4f);
    heading.setSpacingAfter(8f);
    heading.setKeepTogether(true);
    document.add(heading);
  }

  private void addTableHeaderCell(PdfPTable table, String text, PdfFonts fonts) {
    PdfPCell cell = new PdfPCell(new Phrase(text, fonts.tableHeader()));
    cell.setBackgroundColor(BRAND_PURPLE_LIGHT);
    cell.setBorderColor(BORDER_GRAY);
    cell.setBorderWidth(0.75f);
    cell.setPaddingTop(7f);
    cell.setPaddingBottom(7f);
    cell.setPaddingLeft(8f);
    cell.setPaddingRight(8f);
    table.addCell(cell);
  }

  private void addTableBodyCell(PdfPTable table, String text, Font font, Color bg) {
    PdfPCell cell = new PdfPCell(new Phrase(text, font));
    cell.setBackgroundColor(bg);
    cell.setBorderColor(BORDER_GRAY);
    cell.setBorderWidth(0.6f);
    cell.setPaddingTop(6f);
    cell.setPaddingBottom(6f);
    cell.setPaddingLeft(8f);
    cell.setPaddingRight(8f);
    cell.setVerticalAlignment(Element.ALIGN_TOP);
    table.addCell(cell);
  }

  private AIResultDTO resolveLatestAiResult(TranscriptDTO transcript) {
    if (transcript == null || transcript.aiResults() == null || transcript.aiResults().isEmpty()) {
      return null;
    }
    return transcript.aiResults().stream()
        .max(
            Comparator.comparing(AIResultDTO::id, Comparator.nullsFirst(Comparator.naturalOrder())))
        .orElse(null);
  }

  private String safeValue(String value) {
    return (value == null || value.isBlank()) ? "—" : value.trim();
  }

  private String formatStatus(ActionItemStatus status) {
    if (status == null) {
      return "UNKNOWN";
    }
    return status.name().replace('_', ' ');
  }

  private static final class FooterPageEvent extends PdfPageEventHelper {
    private final Font footerFont;
    private final String generatedAt;

    private FooterPageEvent(Font footerFont, LocalDateTime generatedAt) {
      this.footerFont = footerFont;
      this.generatedAt = generatedAt.format(GENERATED_FMT);
    }

    @Override
    public void onEndPage(PdfWriter writer, Document document) {
      Phrase left = new Phrase("AutoMinutes  ·  Generated " + generatedAt, footerFont);
      Phrase right = new Phrase("Page " + writer.getPageNumber(), footerFont);

      float y = document.bottom() - 22f;
      ColumnText.showTextAligned(
          writer.getDirectContent(), Element.ALIGN_LEFT, left, document.left(), y, 0);
      ColumnText.showTextAligned(
          writer.getDirectContent(), Element.ALIGN_RIGHT, right, document.right(), y, 0);
    }
  }

  private record PdfFonts(
      Font eyebrow,
      Font title,
      Font meta,
      Font sectionHeading,
      Font blockLabel,
      Font tableHeader,
      Font body,
      Font bodyBold,
      Font bodySecondary,
      Font mutedItalic,
      Font footer,
      BaseFont boldBase) {

    private static PdfFonts load() throws IOException, DocumentException {
      BaseFont regular = BaseFont.createFont(FONT_REGULAR, BaseFont.IDENTITY_H, BaseFont.EMBEDDED);
      BaseFont bold = BaseFont.createFont(FONT_BOLD, BaseFont.IDENTITY_H, BaseFont.EMBEDDED);
      BaseFont italic = BaseFont.createFont(FONT_ITALIC, BaseFont.IDENTITY_H, BaseFont.EMBEDDED);

      return new PdfFonts(
          new Font(bold, 9f, Font.NORMAL, BRAND_PURPLE),
          new Font(bold, 20f, Font.NORMAL, TEXT_PRIMARY),
          new Font(regular, 9.5f, Font.NORMAL, TEXT_MUTED),
          new Font(bold, 13f, Font.NORMAL, TEXT_PRIMARY),
          new Font(bold, 10f, Font.NORMAL, BRAND_PURPLE),
          new Font(bold, 9.5f, Font.NORMAL, TEXT_PRIMARY),
          new Font(regular, 10f, Font.NORMAL, TEXT_PRIMARY),
          new Font(bold, 10f, Font.NORMAL, TEXT_PRIMARY),
          new Font(regular, 9.5f, Font.NORMAL, TEXT_SECONDARY),
          new Font(italic, 9.5f, Font.NORMAL, TEXT_MUTED),
          new Font(regular, 8.5f, Font.NORMAL, TEXT_MUTED),
          bold);
    }

    private Font statusFont(ActionItemStatus status) {
      if (status == null) {
        return new Font(boldBase, 8.5f, Font.NORMAL, TEXT_MUTED);
      }
      Color color =
          switch (status) {
            case DONE -> new Color(21, 128, 61);
            case IN_PROGRESS -> new Color(29, 78, 216);
            case OPEN -> new Color(180, 83, 9);
            case UNKNOWN -> TEXT_MUTED;
          };
      return new Font(boldBase, 8.5f, Font.NORMAL, color);
    }
  }
}

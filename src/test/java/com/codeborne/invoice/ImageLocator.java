package com.codeborne.invoice;

import java.awt.geom.Point2D;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.contentstream.PDFGraphicsStreamEngine;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.PDImage;
import org.apache.pdfbox.util.Matrix;

/** Finds where images are drawn on the first page of a PDF. */
class ImageLocator extends PDFGraphicsStreamEngine {
  /** Image bounds in PDF points; y grows upwards from the bottom of the page. */
  record Box(float left, float bottom, float right, float top, PDRectangle page) {}

  private final List<Box> images = new ArrayList<>();

  private ImageLocator(PDPage page) {
    super(page);
  }

  static List<Box> images(byte[] pdf) {
    try (PDDocument document = Loader.loadPDF(pdf)) {
      PDPage page = document.getPage(0);
      ImageLocator locator = new ImageLocator(page);
      locator.processPage(page);
      return locator.images;
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  @Override
  public void drawImage(PDImage image) {
    // Images are drawn into the unit square, scaled and moved by the current transformation
    Matrix ctm = getGraphicsState().getCurrentTransformationMatrix();
    images.add(
        new Box(
            ctm.getTranslateX(),
            ctm.getTranslateY(),
            ctm.getTranslateX() + ctm.getScalingFactorX(),
            ctm.getTranslateY() + ctm.getScalingFactorY(),
            getPage().getMediaBox()));
  }

  @Override
  public void appendRectangle(Point2D p0, Point2D p1, Point2D p2, Point2D p3) {}

  @Override
  public void clip(int windingRule) {}

  @Override
  public void moveTo(float x, float y) {}

  @Override
  public void lineTo(float x, float y) {}

  @Override
  public void curveTo(float x1, float y1, float x2, float y2, float x3, float y3) {}

  @Override
  public Point2D getCurrentPoint() {
    return new Point2D.Float();
  }

  @Override
  public void closePath() {}

  @Override
  public void endPath() {}

  @Override
  public void strokePath() {}

  @Override
  public void fillPath(int windingRule) {}

  @Override
  public void fillAndStrokePath(int windingRule) {}

  @Override
  public void shadingFill(org.apache.pdfbox.cos.COSName shadingName) {}
}

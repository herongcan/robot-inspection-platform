package com.example.inspection.simulator;

import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

@Component
public class PlaceholderImageBuilder {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public byte[] build(String pointName, BigDecimal reading, LocalDateTime time) {
        System.setProperty("java.awt.headless", "true");
        BufferedImage image = new BufferedImage(640, 360, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            int seed = Math.abs((pointName == null ? "point" : pointName).hashCode());
            Color from = new Color(30 + seed % 80, 70 + seed % 100, 110 + seed % 100);
            Color to = new Color(120 + seed % 100, 160 + seed % 70, 200 + seed % 50);
            graphics.setPaint(new GradientPaint(0, 0, from, 640, 360, to));
            graphics.fillRect(0, 0, 640, 360);
            graphics.setColor(new Color(255, 255, 255, 40));
            for (int i = 0; i < 6; i++) {
                graphics.fillOval(40 + i * 95, 40 + (i % 3) * 90, 90, 90);
            }
            graphics.setColor(Color.WHITE);
            try {
                graphics.setFont(new Font("SansSerif", Font.BOLD, 30));
                graphics.drawString(pointName == null ? "Inspection Point" : pointName, 40, 90);
                graphics.setFont(new Font("SansSerif", Font.PLAIN, 22));
                graphics.drawString("Reading: " + (reading == null ? "-" : reading.toPlainString()), 40, 140);
                graphics.setFont(new Font("SansSerif", Font.PLAIN, 18));
                graphics.drawString(time == null ? "" : time.format(TIME_FORMAT), 40, 330);
            } catch (Throwable ignored) {
                // Fonts unavailable in a minimal container: keep the plain graphic.
            }
        } finally {
            graphics.dispose();
        }
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try {
            ImageIO.write(image, "png", output);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to encode placeholder image", e);
        }
        return output.toByteArray();
    }
}

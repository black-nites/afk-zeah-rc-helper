package com.sketti.afkzeahrchelper;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import javax.inject.Inject;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

/** Full-canvas blackout with a centered status line and an optional tick-cycle pie. */
class AfkZeahRcHelperOverlay extends Overlay
{
	private final AfkZeahRcHelperPlugin plugin;
	private final AfkZeahRcHelperConfig config;

	@Inject
	AfkZeahRcHelperOverlay(AfkZeahRcHelperPlugin plugin, AfkZeahRcHelperConfig config)
	{
		super(plugin);
		this.plugin = plugin;
		this.config = config;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ALWAYS_ON_TOP);
	}

	@Override
	public Dimension render(Graphics2D g)
	{
		if (!plugin.overlayActive())
		{
			return null;
		}

		Dimension size = g.getClipBounds() != null ? g.getClipBounds().getSize() : new Dimension(765, 503);

		int remainingTicks = plugin.ticksRemaining();
		double remainingSeconds = remainingTicks * AfkZeahRcHelperPlugin.tickSeconds();

		Color overlayColor = config.overlayColor();
		g.setColor(new Color(overlayColor.getRed(), overlayColor.getGreen(), overlayColor.getBlue(), config.overlayOpacity()));
		g.fillRect(0, 0, size.width, size.height);

		g.setFont(new Font(config.fontFamily().toString(), config.fontStyle().getAwtStyle(), config.fontSize()));
		FontMetrics fm = g.getFontMetrics();
		int pieTop = (size.height + fm.getAscent()) / 2;

		if (config.displayMode() != AfkZeahRcHelperConfig.DisplayMode.NONE)
		{
			String text = statusText(remainingTicks, remainingSeconds);
			g.setColor(config.fontColor());
			int x = (size.width - fm.stringWidth(text)) / 2;
			g.drawString(text, x, pieTop);
			pieTop += fm.getDescent() + 10;
		}

		if (config.showTickPie())
		{
			drawTickPie(g, size, pieTop);
		}

		return size;
	}

	/** Pie fills clockwise from 12 o'clock over one gather cycle, resetting the instant real XP confirms it. */
	private void drawTickPie(Graphics2D g, Dimension size, int top)
	{
		int d = config.tickPieSize();
		int px = (size.width - d) / 2;
		double fraction = plugin.tickCycleFraction();

		g.setColor(new Color(255, 255, 255, 60));
		g.draw(new Ellipse2D.Double(px, top, d, d));

		g.setColor(config.tickPieColor());
		g.fill(new Arc2D.Double(px, top, d, d, 90, -360 * fraction, Arc2D.PIE));
	}

	private String statusText(int remainingTicks, double remainingSeconds)
	{
		switch (config.displayMode())
		{
			case TICKS_REMAINING:
				return "~" + remainingTicks + " ticks avg";
			case BOTH:
				return "~" + format(remainingSeconds) + " avg (~" + remainingTicks + " ticks)";
			case TIME_REMAINING:
			default:
				return "~" + format(remainingSeconds) + " avg";
		}
	}

	private static String format(double seconds)
	{
		int s = (int) Math.round(seconds);
		return String.format("%d:%02d", s / 60, s % 60);
	}
}

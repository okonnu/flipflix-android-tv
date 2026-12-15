package com.okonu.flipflix;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.VectorDrawable;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public final class GenreArtworkTest {
    @Test public void everyMovieAndTvGenreHasDistinctDrawableArtworkWithTwoTones() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        for (String kind : new String[]{"movie", "tv"}) {
            List<CatalogFilters.Option> options = new CatalogFilters(kind).options(CatalogFilters.GENRE);
            int[] resources = GenreArtwork.forOptions(options);
            Set<Integer> rendered = new HashSet<>();
            for (int i = 0; i < resources.length; i++) {
                String label = options.get(i).label;
                assertNotEquals(label, 0, resources[i]);
                Drawable icon = context.getDrawable(resources[i]);
                assertTrue(label, icon instanceof VectorDrawable);
                Bitmap bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
                try {
                    icon.setBounds(0, 0, 64, 64); icon.draw(new Canvas(bitmap));
                    int[] pixels = new int[64 * 64]; bitmap.getPixels(pixels, 0, 64, 0, 0, 64, 64);
                    int solid = 0, translucent = 0;
                    for (int pixel : pixels) {
                        int alpha = Color.alpha(pixel);
                        if (alpha >= 250) solid++;
                        if (alpha >= 45 && alpha <= 60) translucent++;
                    }
                    assertTrue(label + " has visible strokes", solid > 30);
                    assertTrue(label + " retains the two-tone fill", translucent > 15);
                    assertTrue(label + " has a distinct silhouette", rendered.add(java.util.Arrays.hashCode(pixels)));
                } finally { bitmap.recycle(); }
            }
            assertEquals(options.size(), rendered.size());
        }
    }
    @Test public void artworkMatchesApprovedSymbolsByStableGenreId() {
        assertEquals(R.drawable.genre_detective, GenreArtwork.forGenre("80"));
        assertEquals(R.drawable.genre_scroll, GenreArtwork.forGenre("36"));
        assertEquals(R.drawable.genre_music_notes, GenreArtwork.forGenre("10402"));
        assertEquals(R.drawable.genre_eye, GenreArtwork.forGenre("53"));
        assertEquals(R.drawable.genre_cowboy_hat, GenreArtwork.forGenre("37"));
        List<CatalogFilters.Option> reordered = java.util.Arrays.asList(
            new CatalogFilters.Option("53", "Localized title"), new CatalogFilters.Option("80", "Another title"));
        assertArrayEquals(new int[]{R.drawable.genre_eye, R.drawable.genre_detective}, GenreArtwork.forOptions(reordered));
        assertEquals(0, GenreArtwork.forGenre("unknown")); assertEquals(0, GenreArtwork.forGenre(null));
    }
}

package com.okonu.flipflix;

import java.util.List;

/** Genre artwork uses catalog IDs, never display labels or option ordering. */
final class GenreArtwork {
    static int[] forOptions(List<CatalogFilters.Option> options) {
        int[] artwork = new int[options.size()];
        for (int i = 0; i < options.size(); i++) artwork[i] = forGenre(options.get(i).value);
        return artwork;
    }
    static int forGenre(String id) {
        if (id == null) return 0;
        switch (id) {
            case "": return R.drawable.genre_film_slate;
            case "28": case "10759": return R.drawable.genre_sword;
            case "12": return R.drawable.genre_compass;
            case "16": return R.drawable.genre_rabbit;
            case "35": return R.drawable.genre_smiley;
            case "80": return R.drawable.genre_detective;
            case "99": return R.drawable.genre_video_camera;
            case "18": return R.drawable.genre_mask_sad;
            case "10751": return R.drawable.genre_users_three;
            case "14": return R.drawable.genre_castle_turret;
            case "36": return R.drawable.genre_scroll;
            case "27": return R.drawable.genre_skull;
            case "10402": return R.drawable.genre_music_notes;
            case "9648": return R.drawable.genre_magnifying_glass;
            case "10749": return R.drawable.genre_heart;
            case "878": case "10765": return R.drawable.genre_flying_saucer;
            case "53": return R.drawable.genre_eye;
            case "10752": return R.drawable.genre_medal_military;
            case "37": return R.drawable.genre_cowboy_hat;
            case "10762": return R.drawable.genre_baby;
            case "10763": return R.drawable.genre_newspaper;
            case "10764": return R.drawable.genre_broadcast;
            case "10766": return R.drawable.genre_flower;
            case "10767": return R.drawable.genre_chats_circle;
            case "10768": return R.drawable.genre_flag;
            default: return 0;
        }
    }
}

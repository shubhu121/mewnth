use desk_art::{FONTS, Layout, THEMES, list, load, sticker, theme};
use image_webp::WebPDecoder;
use serde_json::Value;
use std::{collections::HashSet, io::Cursor, ptr};

#[test]
fn month_numbers_are_one_based_and_independent_of_year() {
    for pack in THEMES {
        assert!(pack.month(0).is_none());
        assert!(pack.month(13).is_none());
        assert!(pack.month(u32::MAX).is_none());
        for number in 1..=12 {
            let month = pack.month(number).unwrap();
            assert_eq!(month.art, format!("{}/months/{number:02}.webp", pack.id));
        }
    }
    assert!(theme("unknown").is_none());
}

#[test]
fn embedded_manifests_match_the_typed_catalog() {
    let ids = ["doodle", "meadow", "peekaboo", "riso", "pantry"];
    assert!(THEMES.iter().map(|t| t.id).eq(ids));
    for id in ids {
        let pack = theme(id).unwrap();
        let key = |file: &str| format!("{id}/{file}");
        let data = load(&key("theme.json")).unwrap();
        let raw: Value = serde_json::from_slice(data).unwrap();
        assert_eq!(raw["id"], id);
        assert_eq!(raw["name"], pack.name);
        assert_eq!(raw["tagline"], pack.tagline);
        assert_eq!(raw["layout"], format!("{:?}", pack.layout).to_lowercase());
        let file = |value: &Value| load(&key(value.as_str().unwrap())).unwrap();
        assert!(file(&raw["fonts"]["title"]) == pack.title_font.bytes);
        assert!(file(&raw["fonts"]["grid"]) == pack.grid_font.bytes);
        for (i, month) in pack.months.iter().enumerate() {
            let style = &raw["months"][i];
            assert_eq!(key(style["art"].as_str().unwrap()), month.art);
            assert_eq!(style["back"].as_str().map(key).as_deref(), month.back);
            match month.title_font {
                Some(font) => assert!(file(&style["titleFont"]) == font.bytes),
                None => assert!(style["titleFont"].is_null()),
            }
            for (name, color) in [
                ("paper", month.paper),
                ("ink", month.ink),
                ("accent", month.accent),
                ("weekend", month.weekend),
                ("todayFill", month.today_fill),
                ("todayInk", month.today_ink),
                ("backdrop", month.backdrop),
            ] {
                let hex = style[name].as_str().unwrap();
                assert!(
                    hex.eq_ignore_ascii_case(&format!("#{color:06x}")),
                    "{id} {i} {name}"
                );
            }
        }
        assert_eq!(pack.stickers.len(), 12);
        for (i, &path) in pack.stickers.iter().enumerate() {
            assert_eq!(path, key(raw["stickers"][i].as_str().unwrap()));
            assert_eq!(sticker(path), Some(path));
        }
    }
}

#[test]
fn registered_fonts_are_distinct_licensed_and_cover_calendar_text() {
    assert_eq!(FONTS.len(), 18);
    let mut fonts = HashSet::new();
    for font in FONTS {
        assert!(fonts.insert(font.bytes));
        assert!(font.license.contains("SIL OPEN FONT LICENSE Version 1.1"));
        assert!(font.supports("ABCDEFGHIJKLMNOPQRSTUVWXYZ abcdefghijklmnopqrstuvwxyz 0123456789"));
    }
    let pack = theme("pantry").unwrap();
    let january = pack.month(1).unwrap();
    assert_eq!(pack.title_for(january, "January").family, "Caprasimo");
    assert_eq!(pack.title_for(january, "जनवरी").family, "Nunito");
    assert_eq!(pack.grid_font.family, "Outfit");
    assert_eq!(pack.grid_font.weight, 570);
    assert_eq!(pack.title_font.weight, 740);
    assert!(ptr::eq(pack.grid_font, theme("meadow").unwrap().grid_font));
    let overrides: HashSet<_> = pack
        .months
        .iter()
        .map(|m| m.title_font.unwrap().family)
        .collect();
    assert_eq!(overrides.len(), 12);
}

#[test]
fn only_exact_catalog_keys_resolve() {
    assert_eq!(list("").count(), 181);
    assert_eq!(list("doodle/backs/").count(), 12);
    assert_eq!(list("riso/backs/").count(), 0);
    for path in list("") {
        assert!(!load(path).unwrap().is_empty(), "{path}");
    }
    for path in [
        "",
        "../theme.json",
        "other/stickers/love.webp",
        "https://invalid.example",
    ] {
        assert!(load(path).is_none());
        assert!(sticker(path).is_none());
    }
    assert!(sticker("meadow/months/03.webp").is_none());
}

fn check_image(path: &str, size: (u32, u32), alpha: bool) {
    let mut image = WebPDecoder::new(Cursor::new(load(path).unwrap())).unwrap();
    assert_eq!(image.dimensions(), size, "{path}");
    assert_eq!(image.has_alpha(), alpha, "{path}");
    assert!(!image.is_animated(), "{path}");
    let mut pixels = vec![0; image.output_buffer_size().unwrap()];
    image.read_image(&mut pixels).unwrap();
    if alpha {
        let (rgba, _) = pixels.as_chunks::<4>();
        assert!(rgba.iter().any(|p| p[3] == 0), "{path}");
        assert!(rgba.iter().any(|p| p[3] == 255), "{path}");
    }
}

#[test]
fn every_front_reverse_and_sticker_decodes_with_its_original_alpha() {
    let mut fronts = HashSet::new();
    for pack in THEMES {
        let (height, alpha) = match pack.layout {
            Layout::Card | Layout::Stand => (810, true),
            Layout::Postcard | Layout::Split => (1152, false),
            Layout::Strip => (1440, true),
        };
        for month in &pack.months {
            check_image(month.art, (1440, height), alpha);
            assert!(fronts.insert(load(month.art).unwrap()));
            assert_eq!(month.back.is_some(), pack.layout == Layout::Card);
            if let Some(back) = month.back {
                check_image(back, (1440, 810), true);
            }
        }
        for path in pack.stickers {
            check_image(path, (512, 512), true);
        }
    }
    assert_eq!(fronts.len(), 60);
}

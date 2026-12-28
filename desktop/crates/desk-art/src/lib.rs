use std::sync::OnceLock;

#[derive(Clone, Copy, Debug, Eq, PartialEq)]
pub enum Layout {
    Card,
    Postcard,
    Stand,
    Split,
    Strip,
}

pub struct Font {
    pub family: &'static str,
    pub weight: u16,
    pub bytes: &'static [u8],
    pub license: &'static str,
    face: OnceLock<ttf_parser::Face<'static>>,
}

impl Font {
    pub fn supports(&self, text: &str) -> bool {
        let face = self
            .face
            .get_or_init(|| ttf_parser::Face::parse(self.bytes, 0).expect("build-checked font"));
        text.chars()
            .all(|c| c.is_whitespace() || face.glyph_index(c).is_some())
    }
}

pub struct Theme {
    pub id: &'static str,
    pub name: &'static str,
    pub tagline: &'static str,
    pub layout: Layout,
    pub title_font: &'static Font,
    pub grid_font: &'static Font,
    pub months: [Month; 12],
    pub stickers: &'static [&'static str],
}

pub struct Month {
    pub art: &'static str,
    pub back: Option<&'static str>,
    pub title_font: Option<&'static Font>,
    pub paper: u32,
    pub ink: u32,
    pub accent: u32,
    pub weekend: u32,
    pub today_fill: u32,
    pub today_ink: u32,
    pub backdrop: u32,
}

impl Theme {
    pub fn month(&self, number: u32) -> Option<&Month> {
        self.months.get(number.checked_sub(1)? as usize)
    }

    pub fn title_for(&self, month: &Month, text: &str) -> &'static Font {
        month
            .title_font
            .filter(|font| font.supports(text))
            .unwrap_or(self.title_font)
    }
}

include!(concat!(env!("OUT_DIR"), "/catalog.rs"));

pub static THEMES: &[Theme] = PACKS;
pub static FONTS: &[Font] = &FACES;

pub fn theme(id: &str) -> Option<&'static Theme> {
    THEMES.iter().find(|theme| theme.id == id)
}

pub fn sticker(path: &str) -> Option<&'static str> {
    THEMES
        .iter()
        .flat_map(|theme| theme.stickers)
        .copied()
        .find(|&sticker| sticker == path)
}

pub fn load(path: &str) -> Option<&'static [u8]> {
    let index = ASSETS.binary_search_by_key(&path, |&(key, _)| key).ok()?;
    Some(ASSETS[index].1)
}

pub fn list(prefix: &str) -> impl Iterator<Item = &'static str> {
    ASSETS
        .iter()
        .map(|&(key, _)| key)
        .filter(move |key| key.starts_with(prefix))
}

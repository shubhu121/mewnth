use proc_macro2::TokenStream;
use quote::quote;
use serde::Deserialize;
use std::{collections::BTreeMap, env, fs, path::PathBuf};
use ttf_parser::{Face, name_id};

const ROOT: &str = "../../../shared/src/commonMain/composeResources/files/themes";
const IDS: [&str; 5] = ["doodle", "meadow", "peekaboo", "riso", "pantry"];

#[derive(Deserialize)]
struct Pack {
    id: String,
    name: String,
    tagline: String,
    layout: String,
    fonts: Fonts,
    months: [Style; 12],
    stickers: Vec<String>,
}

#[derive(Deserialize)]
struct Fonts {
    title: String,
    grid: String,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct Style {
    art: String,
    back: Option<String>,
    title_font: Option<String>,
    paper: String,
    ink: String,
    accent: String,
    weekend: String,
    today_fill: String,
    today_ink: String,
    backdrop: String,
}

#[derive(Default)]
struct Catalog {
    assets: BTreeMap<String, TokenStream>,
    fonts: Vec<EmbeddedFont>,
}

struct EmbeddedFont {
    bytes: Vec<u8>,
    license: String,
    definition: TokenStream,
}

fn key(id: &str, relative: &str) -> String {
    assert!(
        relative.split('/').all(|part| {
            !part.is_empty()
                && !matches!(part, "." | "..")
                && part
                    .bytes()
                    .all(|c| c.is_ascii_alphanumeric() || b"-_.".contains(&c))
        }),
        "invalid asset key: {id}/{relative}"
    );
    format!("{id}/{relative}")
}

fn rgb(value: String) -> u32 {
    let hex = value.strip_prefix('#').unwrap_or(&value);
    assert!(
        hex.len() == 6 && hex.bytes().all(|c| c.is_ascii_hexdigit()),
        "expected #RRGGBB: {value}"
    );
    u32::from_str_radix(hex, 16).unwrap()
}

fn license_key(id: &str, family: &str) -> String {
    let ofl = format!("OFL-{}.txt", family.replace(' ', ""));
    let filename = fs::read_dir(format!("{ROOT}/{id}/fonts"))
        .unwrap()
        .map(|entry| entry.unwrap().file_name().into_string().unwrap())
        .find(|name| name.eq_ignore_ascii_case(&ofl))
        .unwrap_or_else(|| panic!("{id}: missing {ofl}"));
    key(id, &format!("fonts/{filename}"))
}

impl Catalog {
    fn file(&mut self, id: &str, relative: &str) -> String {
        let path = key(id, relative);
        let source = format!("/{ROOT}/{path}");
        self.assets.insert(
            path.clone(),
            quote!(include_bytes!(concat!(env!("CARGO_MANIFEST_DIR"), #source))),
        );
        path
    }

    fn font(&mut self, id: &str, relative: &str) -> TokenStream {
        let path = key(id, relative);
        let bytes = fs::read(format!("{ROOT}/{path}")).unwrap_or_else(|e| panic!("{path}: {e}"));
        let face = Face::parse(&bytes, 0).unwrap_or_else(|e| panic!("{path}: {e}"));
        let family = [name_id::TYPOGRAPHIC_FAMILY, name_id::FAMILY]
            .into_iter()
            .find_map(|field| {
                face.names()
                    .into_iter()
                    .filter(|name| name.name_id == field)
                    .find_map(|name| name.to_string())
            })
            .unwrap_or_else(|| panic!("{path}: no Unicode family name"));
        let weight = face.weight().to_number();
        let license_path = license_key(id, &family);
        let license = fs::read_to_string(format!("{ROOT}/{license_path}")).unwrap();
        assert!(
            license.contains("SIL OPEN FONT LICENSE Version 1.1"),
            "{license_path}"
        );
        let index = self
            .fonts
            .iter()
            .position(|font| font.bytes == bytes && font.license == license)
            .unwrap_or_else(|| {
                let source = format!("/{ROOT}/{path}");
                let notice = format!("/{ROOT}/{license_path}");
                let definition = quote!(Font {
                    family: #family,
                    weight: #weight,
                    bytes: include_bytes!(concat!(env!("CARGO_MANIFEST_DIR"), #source)),
                    license: include_str!(concat!(env!("CARGO_MANIFEST_DIR"), #notice)),
                    face: OnceLock::new(),
                });
                self.fonts.push(EmbeddedFont {
                    bytes,
                    license,
                    definition,
                });
                self.fonts.len() - 1
            });
        self.assets.insert(path, quote!(FONTS[#index].bytes));
        self.assets
            .insert(license_path, quote!(FONTS[#index].license.as_bytes()));
        quote!(&FONTS[#index])
    }

    fn month(&mut self, id: &str, style: Style) -> TokenStream {
        let art = self.file(id, &style.art);
        let back = match style.back {
            Some(file) => {
                let path = self.file(id, &file);
                quote!(Some(#path))
            }
            None => quote!(None),
        };
        let title_font = match style.title_font {
            Some(file) => {
                let font = self.font(id, &file);
                quote!(Some(#font))
            }
            None => quote!(None),
        };
        let [paper, ink, accent, weekend, today_fill, today_ink, backdrop] = [
            style.paper,
            style.ink,
            style.accent,
            style.weekend,
            style.today_fill,
            style.today_ink,
            style.backdrop,
        ]
        .map(rgb);
        quote!(Month {
            art: #art, back: #back, title_font: #title_font,
            paper: #paper, ink: #ink, accent: #accent, weekend: #weekend,
            today_fill: #today_fill, today_ink: #today_ink, backdrop: #backdrop,
        })
    }

    fn theme(&mut self, id: &str) -> TokenStream {
        let path = self.file(id, "theme.json");
        let bytes = fs::read(format!("{ROOT}/{path}")).unwrap();
        let pack: Pack = serde_json::from_slice(&bytes).unwrap_or_else(|e| panic!("{path}: {e}"));
        assert_eq!(pack.id, id, "{path}");
        let name = pack.name;
        let tagline = pack.tagline;
        let layout = match pack.layout.as_str() {
            "card" => quote!(Layout::Card),
            "postcard" => quote!(Layout::Postcard),
            "stand" => quote!(Layout::Stand),
            "split" => quote!(Layout::Split),
            "strip" => quote!(Layout::Strip),
            other => panic!("{path}: unknown layout {other}"),
        };
        let title = self.font(id, &pack.fonts.title);
        let grid = self.font(id, &pack.fonts.grid);
        let months = pack.months.map(|style| self.month(id, style));
        let stickers = pack.stickers.iter().map(|file| self.file(id, file));
        quote!(Theme {
            id: #id, name: #name, tagline: #tagline, layout: #layout,
            title_font: #title, grid_font: #grid,
            months: [#(#months),*], stickers: &[#(#stickers),*],
        })
    }
}

fn main() {
    println!("cargo::rerun-if-changed={ROOT}");
    let mut catalog = Catalog::default();
    let themes = IDS.map(|id| catalog.theme(id));
    let font_count = catalog.fonts.len();
    let fonts = catalog.fonts.into_iter().map(|font| font.definition);
    let assets = catalog
        .assets
        .into_iter()
        .map(|(key, data)| quote!((#key, #data)));
    let source = quote! {
        static PACKS: &[Theme] = &[#(#themes),*];
        static FACES: [Font; #font_count] = [#(#fonts),*];
        static ASSETS: &[(&str, &[u8])] = &[#(#assets),*];
    };
    let out = PathBuf::from(env::var_os("OUT_DIR").unwrap());
    fs::write(out.join("catalog.rs"), source.to_string()).unwrap();
}

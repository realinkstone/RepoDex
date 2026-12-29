// The Mac parts of a page, in the WebKit the system already has.
use crate::page::Page;
use crate::send;
use objc2::rc::Retained;
use objc2::{MainThreadMarker, MainThreadOnly};
use objc2_foundation::{NSString, NSURL};
use objc2_web_kit::{WKUserScript, WKUserScriptInjectionTime};
use serde_json::json;
use std::cell::RefCell;
use std::rc::Rc;
use tao::window::{Window, WindowBuilder};
use wry::{WebView, WebViewBuilder, WebViewExtMacOS};

pub use crate::shared::{setup, Setup};

// The script the app set to run first, so the next one takes its place and every other script stays.
#[derive(Default)]
pub struct First {
    last: Option<Retained<WKUserScript>>,
}

// A Mac app with no Dock icon hides its windows from the Dock already.
pub fn window(builder: WindowBuilder, _shown: bool) -> WindowBuilder {
    builder
}

pub fn configure<'a>(builder: WebViewBuilder<'a>, setup: &Setup, loading: Rc<RefCell<Option<u64>>>) -> WebViewBuilder<'a> {
    // A proxy needs macOS 14, which wry only allows with a feature this helper leaves off, so pages go direct.
    let _ = &setup.proxy;
    crate::shared::configure(builder, loading)
}

pub fn build(builder: WebViewBuilder, window: &Window) -> wry::Result<WebView> {
    builder.build(window)
}

pub fn attach(_page: &Page) -> Result<(), String> {
    Ok(())
}

// Markup is shown with the address as its base, so it runs as that site with its cookies.
pub fn load(page: &Page, url: &str, html: Option<String>) -> Result<(), String> {
    match html {
        Some(markup) => {
            let base = NSURL::URLWithString(&NSString::from_str(url));
            unsafe { page.webview.webview().loadHTMLString_baseURL(&NSString::from_str(&markup), base.as_deref()) };
            Ok(())
        }
        None => page.webview.load_url(url).map_err(|e| e.to_string()),
    }
}

pub fn run_first(page: &Page, id: u64, script: &str) {
    let Some(mtm) = MainThreadMarker::new() else {
        send(json!({ "id": id, "error": "not on the main thread" }));
        return;
    };
    let manager = page.webview.manager();
    let mut first = page.first.borrow_mut();
    unsafe {
        // WebKit can only take every script away, so the ones wry added, its ipc among them, go back as they were.
        // The list WebKit gives is live, so it is copied before it is emptied.
        let now: Vec<Retained<WKUserScript>> = manager.userScripts().iter().collect();
        manager.removeAllUserScripts();
        for kept in now {
            let swapped = first.last.as_ref().is_some_and(|last| Retained::as_ptr(last) == Retained::as_ptr(&kept));
            if !swapped {
                manager.addUserScript(&kept);
            }
        }
        let added = WKUserScript::initWithSource_injectionTime_forMainFrameOnly(
            WKUserScript::alloc(mtm),
            &NSString::from_str(script),
            WKUserScriptInjectionTime::AtDocumentStart,
            false,
        );
        manager.addUserScript(&added);
        first.last = Some(added);
    }
    send(json!({ "id": id }));
}

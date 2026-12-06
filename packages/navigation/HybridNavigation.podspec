require "json"

package = JSON.parse(File.read(File.join(__dir__, "package.json")))

Pod::Spec.new do |s|
  s.name         = "HybridNavigation"
  s.version      = package["version"]
  s.summary      = package["description"]
  s.homepage     = package["homepage"]
  s.license      = package["license"]
  s.authors      = package["author"]

  s.platforms    = { :ios => min_ios_version_supported }
  s.source       = { :git => "https://github.com/listenzz/hybrid-navigation.git", :tag => "#{s.version}" }

  s.source_files = "ios/**/*.{h,m,mm,cpp}"
  s.private_header_files = [
    "ios/React/HBDNativeNavigation.h",
    "ios/React/HBDNativeEvent.h",
    "ios/React/HBDNavigationCommandQueue.h",
    "ios/Navigator/HBDNavigatorRegistry.h",
    "ios/ViewController/HBDReactViewController.h",
    "ios/ViewController/HBDFadeAnimation.h",
    "ios/View/HBDRootView.h",
    "ios/View/UIImage+WithBadge.h",
  ]

  install_modules_dependencies(s)
end

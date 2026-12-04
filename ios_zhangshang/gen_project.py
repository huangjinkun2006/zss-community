#!/usr/bin/env python3
"""生成最小可用的 Xcode 工程文件 ZhangshangSheng.xcodeproj/project.pbxproj"""
import os

PROJ = os.path.dirname(os.path.abspath(__file__))
PB = os.path.join(PROJ, "ZhangshangSheng.xcodeproj", "project.pbxproj")
os.makedirs(os.path.dirname(PB), exist_ok=True)

# 24位十六进制ID生成器
counter = [0xA10000000000000000000001]
def uid():
    v = f"{counter[0]:024X}"
    counter[0] += 1
    return v

IDS = {}
for k in ["root","mainGroup","products","appProduct","srcGroup",
          "appDelegate","viewController","secureStore","infoPlist",
          "appPhase","frameworksPhase","resourcesPhase",
          "target","projectCfg","debugCfg","releaseCfg","debugProjCfg","releaseProjCfg","projCfgList",
          "fileAppDelegate","fileViewController","fileSecureStore","fileInfoPlist"]:
    IDS[k] = uid()

content = f"""// !$*UTF8*$!
{{
	archiveVersion = 1;
	classes = {{
	}};
	objectVersion = 56;
	objects = {{

/* Begin PBXBuildFile section */
		{IDS['fileAppDelegate']} /* AppDelegate.swift in Sources */ = {{isa = PBXBuildFile; fileRef = {IDS['appDelegate']} /* AppDelegate.swift */; }};
		{IDS['fileViewController']} /* ViewController.swift in Sources */ = {{isa = PBXBuildFile; fileRef = {IDS['viewController']} /* ViewController.swift */; }};
		{IDS['fileSecureStore']} /* SecureStore.swift in Sources */ = {{isa = PBXBuildFile; fileRef = {IDS['secureStore']} /* SecureStore.swift */; }};
/* End PBXBuildFile section */

/* Begin PBXFileReference section */
		{IDS['appProduct']} /* ZhangshangSheng.app */ = {{isa = PBXFileReference; explicitFileType = wrapper.application; includeInIndex = 0; path = ZhangshangSheng.app; sourceTree = BUILT_PRODUCTS_DIR; }};
		{IDS['appDelegate']} /* AppDelegate.swift */ = {{isa = PBXFileReference; lastKnownFileType = sourcecode.swift; path = AppDelegate.swift; sourceTree = "<group>"; }};
		{IDS['viewController']} /* ViewController.swift */ = {{isa = PBXFileReference; lastKnownFileType = sourcecode.swift; path = ViewController.swift; sourceTree = "<group>"; }};
		{IDS['secureStore']} /* SecureStore.swift */ = {{isa = PBXFileReference; lastKnownFileType = sourcecode.swift; path = SecureStore.swift; sourceTree = "<group>"; }};
		{IDS['infoPlist']} /* Info.plist */ = {{isa = PBXFileReference; lastKnownFileType = text.plist.xml; path = Info.plist; sourceTree = "<group>"; }};
/* End PBXFileReference section */

/* Begin PBXFrameworksBuildPhase section */
		{IDS['frameworksPhase']} /* Frameworks */ = {{
			isa = PBXFrameworksBuildPhase;
			buildActionMask = 2147483647;
			files = (
			);
			runOnlyForDeploymentPostprocessing = 0;
		}};
/* End PBXFrameworksBuildPhase section */

/* Begin PBXGroup section */
		{IDS['mainGroup']} = {{
			isa = PBXGroup;
			children = (
				{IDS['srcGroup']} /* ZhangshangSheng */,
				{IDS['products']} /* Products */,
			);
			sourceTree = "<group>";
		}};
		{IDS['srcGroup']} /* ZhangshangSheng */ = {{
			isa = PBXGroup;
			children = (
				{IDS['appDelegate']} /* AppDelegate.swift */,
				{IDS['viewController']} /* ViewController.swift */,
				{IDS['secureStore']} /* SecureStore.swift */,
				{IDS['infoPlist']} /* Info.plist */,
			);
			path = ZhangshangSheng;
			sourceTree = "<group>";
		}};
		{IDS['products']} /* Products */ = {{
			isa = PBXGroup;
			children = (
				{IDS['appProduct']} /* ZhangshangSheng.app */,
			);
			name = Products;
			sourceTree = "<group>";
		}};
/* End PBXGroup section */

/* Begin PBXNativeTarget section */
		{IDS['target']} /* ZhangshangSheng */ = {{
			isa = PBXNativeTarget;
			buildConfigurationList = {IDS['projectCfg']} /* Build configuration list for PBXNativeTarget "ZhangshangSheng" */;
			buildPhases = (
				{IDS['appPhase']} /* Sources */,
				{IDS['frameworksPhase']} /* Frameworks */,
				{IDS['resourcesPhase']} /* Resources */,
			);
			buildRules = (
			);
			dependencies = (
			);
			name = ZhangshangSheng;
			productName = ZhangshangSheng;
			productReference = {IDS['appProduct']} /* ZhangshangSheng.app */;
			productType = "com.apple.product-type.application";
		}};
/* End PBXNativeTarget section */

/* Begin PBXProject section */
		{IDS['root']} /* Project object */ = {{
			isa = PBXProject;
			attributes = {{
				BuildIndependentTargetsInParallel = 1;
				LastSwiftUpdateCheck = 2650;
				LastUpgradeCheck = 2650;
				TargetAttributes = {{
					{IDS['target']} = {{
						CreatedOnToolsVersion = 26.5;
					}};
				}};
			}};
			buildConfigurationList = {IDS['projCfgList']} /* Build configuration list for PBXProject "ZhangshangSheng" */;
			compatibilityVersion = "Xcode 14.0";
			developmentRegion = en;
			hasScannedForEncodings = 0;
			knownRegions = (
				en,
				Base,
			);
			mainGroup = {IDS['mainGroup']};
			productRefGroup = {IDS['products']} /* Products */;
			projectDirPath = "";
			projectRoot = "";
			targets = (
				{IDS['target']} /* ZhangshangSheng */,
			);
		}};
/* End PBXProject section */

/* Begin PBXResourcesBuildPhase section */
		{IDS['resourcesPhase']} /* Resources */ = {{
			isa = PBXResourcesBuildPhase;
			buildActionMask = 2147483647;
			files = (
			);
			runOnlyForDeploymentPostprocessing = 0;
		}};
/* End PBXResourcesBuildPhase section */

/* Begin PBXSourcesBuildPhase section */
		{IDS['appPhase']} /* Sources */ = {{
			isa = PBXSourcesBuildPhase;
			buildActionMask = 2147483647;
			files = (
				{IDS['fileAppDelegate']} /* AppDelegate.swift in Sources */,
				{IDS['fileViewController']} /* ViewController.swift in Sources */,
				{IDS['fileSecureStore']} /* SecureStore.swift in Sources */,
			);
			runOnlyForDeploymentPostprocessing = 0;
		}};
/* End PBXSourcesBuildPhase section */

/* Begin XCBuildConfiguration section */
		{IDS['debugCfg']} /* Debug */ = {{
			isa = XCBuildConfiguration;
			buildSettings = {{
				ASSETCATALOG_COMPILER_GENERATE_SWIFT_ASSET_SYMBOL_EXTENSIONS = 1;
				CODE_SIGN_STYLE = Manual;
				CODE_SIGN_IDENTITY = "-";
				PROVISIONING_PROFILE_SPECIFIER = "";
				CURRENT_PROJECT_VERSION = 2;
				DEBUG_INFORMATION_FORMAT = dwarf;
				ENABLE_TESTABILITY = 1;
				GCC_OPTIMIZATION_LEVEL = 0;
				INFOPLIST_FILE = ZhangshangSheng/Info.plist;
				IPHONEOS_DEPLOYMENT_TARGET = 15.0;
				LD_RUNPATH_SEARCH_PATHS = (
					"$(inherited)",
					"@executable_path/Frameworks",
				);
				MARKETING_VERSION = 2.0;
				PRODUCT_BUNDLE_IDENTIFIER = com.kos.zss.ios;
				PRODUCT_NAME = "$(TARGET_NAME)";
				SWIFT_EMIT_LOC_STRINGS = 1;
				SWIFT_VERSION = 5.0;
				TARGETED_DEVICE_FAMILY = "1,2";
			}};
			name = Debug;
		}};
		{IDS['releaseCfg']} /* Release */ = {{
			isa = XCBuildConfiguration;
			buildSettings = {{
				CODE_SIGN_STYLE = Manual;
				CODE_SIGN_IDENTITY = "-";
				PROVISIONING_PROFILE_SPECIFIER = "";
				CURRENT_PROJECT_VERSION = 2;
				DEBUG_INFORMATION_FORMAT = "dwarf-with-dsym";
				INFOPLIST_FILE = ZhangshangSheng/Info.plist;
				IPHONEOS_DEPLOYMENT_TARGET = 15.0;
				LD_RUNPATH_SEARCH_PATHS = (
					"$(inherited)",
					"@executable_path/Frameworks",
				);
				MARKETING_VERSION = 2.0;
				PRODUCT_BUNDLE_IDENTIFIER = com.kos.zss.ios;
				PRODUCT_NAME = "$(TARGET_NAME)";
				SWIFT_EMIT_LOC_STRINGS = 1;
				SWIFT_VERSION = 5.0;
				TARGETED_DEVICE_FAMILY = "1,2";
			}};
			name = Release;
		}};
		{IDS['debugProjCfg']} /* Debug */ = {{
			isa = XCBuildConfiguration;
			buildSettings = {{
				ALWAYS_SEARCH_USER_PATHS = 0;
				CLANG_ENABLE_MODULES = 1;
				CLANG_ENABLE_OBJC_ARC = 1;
				CLANG_WARN_BLOCK_CAPTURE_AUTORELEASING = 1;
				CLANG_WARN_BOOL_CONVERSION = 1;
				CLANG_WARN_COMMA = 1;
				CLANG_WARN_CONSTANT_CONVERSION = 1;
				CLANG_WARN_DIRECT_OBJC_ISA_USAGE = YES_ERROR;
				CLANG_WARN_EMPTY_BODY = 1;
				CLANG_WARN_ENUM_CONVERSION = 1;
				CLANG_WARN_INFINITE_RECURSION = 1;
				CLANG_WARN_INT_CONVERSION = 1;
				CLANG_WARN_NON_LITERAL_NULL_CONVERSION = 1;
				CLANG_WARN_OBJC_LITERAL_CONVERSION = 1;
				CLANG_WARN_OBJC_ROOT_CLASS = YES_ERROR;
				CLANG_WARN_RANGE_LOOP_ANALYSIS = 1;
				CLANG_WARN_STRICT_PROTOTYPES = 1;
				CLANG_WARN_SUSPICIOUS_MOVE = 1;
				CLANG_WARN_UNREACHABLE_CODE = 1;
				CLANG_WARN__DUPLICATE_METHOD_MATCH = 1;
				COPY_PHASE_STRIP = 0;
				ENABLE_STRICT_OBJC_MSGSEND = 1;
				ENABLE_USER_SCRIPT_SANDBOXING = 1;
				GCC_C_LANGUAGE_STANDARD = gnu17;
				GCC_DYNAMIC_NO_PIC = 0;
				GCC_NO_COMMON_BLOCKS = 1;
				GCC_OPTIMIZATION_LEVEL = 0;
				GCC_PREPROCESSOR_DEFINITIONS = (
					"DEBUG=1",
					"$(inherited)",
				);
				GCC_WARN_64_TO_32_BIT_CONVERSION = 1;
				GCC_WARN_ABOUT_RETURN_TYPE = YES_ERROR;
				GCC_WARN_UNDECLARED_SELECTOR = 1;
				GCC_WARN_UNINITIALIZED_AUTOS = 1;
				GCC_WARN_UNUSED_FUNCTION = 1;
				GCC_WARN_UNUSED_VARIABLE = 1;
				IPHONEOS_DEPLOYMENT_TARGET = 15.0;
				MTL_ENABLE_DEBUG_INFO = INCLUDE_SOURCE;
				MTL_FAST_MATH = 1;
				ONLY_ACTIVE_ARCH = 1;
				SDKROOT = iphoneos;
				SWIFT_ACTIVE_COMPILATION_CONDITIONS = "DEBUG $(inherited)";
				SWIFT_OPTIMIZATION_LEVEL = "-Onone";
			}};
			name = Debug;
		}};
		{IDS['releaseProjCfg']} /* Release */ = {{
			isa = XCBuildConfiguration;
			buildSettings = {{
				ALWAYS_SEARCH_USER_PATHS = 0;
				CLANG_ENABLE_MODULES = 1;
				CLANG_ENABLE_OBJC_ARC = 1;
				COPY_PHASE_STRIP = 0;
				ENABLE_NS_ASSERTIONS = 0;
				ENABLE_STRICT_OBJC_MSGSEND = 1;
				ENABLE_USER_SCRIPT_SANDBOXING = 1;
				GCC_C_LANGUAGE_STANDARD = gnu17;
				GCC_NO_COMMON_BLOCKS = 1;
				GCC_WARN_64_TO_32_BIT_CONVERSION = 1;
				GCC_WARN_ABOUT_RETURN_TYPE = YES_ERROR;
				GCC_WARN_UNDECLARED_SELECTOR = 1;
				GCC_WARN_UNINITIALIZED_AUTOS = 1;
				GCC_WARN_UNUSED_FUNCTION = 1;
				GCC_WARN_UNUSED_VARIABLE = 1;
				IPHONEOS_DEPLOYMENT_TARGET = 15.0;
				MTL_FAST_MATH = 1;
				SDKROOT = iphoneos;
				SWIFT_COMPILATION_MODE = wholemodule;
				SWIFT_OPTIMIZATION_LEVEL = "-O";
				VALIDATE_PRODUCT = 1;
			}};
			name = Release;
		}};
/* End XCBuildConfiguration section */

/* Begin XCConfigurationList section */
		{IDS['projectCfg']} /* Build configuration list for PBXNativeTarget "ZhangshangSheng" */ = {{
			isa = XCConfigurationList;
			buildConfigurations = (
				{IDS['debugCfg']} /* Debug */,
				{IDS['releaseCfg']} /* Release */,
			);
			defaultConfigurationIsVisible = 0;
			defaultConfigurationName = Release;
		}};
		{IDS['projCfgList']} /* Build configuration list for PBXProject "ZhangshangSheng" */ = {{
			isa = XCConfigurationList;
			buildConfigurations = (
				{IDS['debugProjCfg']} /* Debug */,
				{IDS['releaseProjCfg']} /* Release */,
			);
			defaultConfigurationIsVisible = 0;
			defaultConfigurationName = Release;
		}};
/* End XCConfigurationList section */
	}};
	rootObject = {IDS['root']} /* Project object */;
}}
"""
open(PB, "w").write(content)
print("生成工程文件:", PB)

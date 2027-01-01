import 'package:flutter/widgets.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations.dart';
import 'package:room_planner_ar/l10n/generated/app_localizations_en.dart';

/// Test-only pseudo-locale: accents plus ~40% extra length, wrapped in
/// brackets, so clipped or hardcoded text is visible.
String pseudo(String s) {
  const map = {
    'a': 'á',
    'e': 'é',
    'i': 'í',
    'o': 'ó',
    'u': 'ú',
    'c': 'ç',
    'n': 'ñ',
    'A': 'Á',
    'E': 'É',
    'I': 'Í',
    'O': 'Ó',
    'U': 'Ú',
    'N': 'Ñ',
  };
  final accented = s.split('').map((c) => map[c] ?? c).join();
  final padding = ' ${'~' * (s.length * 0.4).ceil()}';
  return '[$accented$padding]';
}

/// Every ARB key must be listed in [PseudoAppLocalizations.keys]; a test
/// compares the list with `app_en.arb`, so a new string cannot be forgotten.
class PseudoAppLocalizations extends AppLocalizationsEn {
  PseudoAppLocalizations() : super('en');

  static const keys = {
    'appTitle',
    'galleryTitleDesigns',
    'galleryTitleScans',
    'galleryTabDesigns',
    'galleryTabScans',
    'galleryItemCount',
    'galleryRetry',
    'galleryGroup7',
    'galleryGroup30',
    'galleryGroupOlder',
    'galleryEmptyDesignsTitle',
    'galleryEmptyDesignsHint',
    'galleryEmptyScansTitle',
    'galleryEmptyScansHint',
    'galleryErrorDesigns',
    'galleryErrorScans',
    'galleryRefreshFailedDesigns',
    'galleryRefreshFailedScans',
    'galleryLoading',
    'galleryCardLabel',
    'galleryAdd',
    'galleryAddDesign',
    'galleryAddScan',
    'galleryStarting',
    'galleryBack',
    'galleryComingSoonTitle',
    'galleryComingSoonMessage',
    'galleryGuide',
    'galleryMore',
    'galleryViewGrid',
    'galleryViewList',
    'gallerySearch',
    'galleryCancel',
    'galleryClearSearch',
    'galleryNoResultsDesigns',
    'galleryNoResultsScans',
    'galleryNoResultsHint',
    'gallerySearchCount',
    'galleryCheckingAr',
    'galleryDone',
    'gallerySelectItems',
    'galleryDelete',
    'galleryDeleteAll',
    'gallerySelectedCount',
    'galleryDeleteSelectedDesigns',
    'galleryDeleteAllDesigns',
    'galleryDeleteFoundDesigns',
    'galleryDeleteFailedDesigns',
    'galleryDeleteSelectedScans',
    'galleryDeleteAllScans',
    'galleryDeleteFoundScans',
    'galleryDeleteFailedScans',
    'galleryDeleteMessage',
    'galleryDeleteFoundMessage',
    'connectionLostBanner',
    'connectionRestoredBanner',
    'stateOfflineTitle',
    'stateOfflineMessage',
    'stateErrorTitle',
    'stateErrorMessage',
    'stateRetry',
    'splashSkip',
    'launchLoading',
    'launchErrorMessage',
    'launchOfflineMessage',
    'launchContinue',
    'launchStillOffline',
    'updateAction',
    'updateLater',
    'updateRequiredTitle',
    'updateRequiredMessage',
    'updateAvailableTitle',
    'updateAvailableMessage',
    'updateStoreCouldNotOpen',
    'updateInstallFromTestChannel',
    'cameraExplanationTitle',
    'cameraExplanationMessage',
    'cameraExplanationMessageNoScans',
    'cameraContinue',
    'cameraSettingsTitle',
    'cameraSettingsMessage',
    'cameraSettingsMessageScan',
    'cameraCancel',
    'cameraOpenSettings',
    'cameraSettingsFailedTitle',
    'cameraSettingsFailedMessageIos',
    'cameraSettingsFailedMessageAndroid',
    'cameraRestrictedTitle',
    'cameraRestrictedMessage',
    'cameraOk',
    'arEntryClose',
    'arEntryOk',
    'arEntryOfflineMessage',
    'arEntryServicesOfflineMessage',
    'arEntryCheckFailedMessage',
    'arEntryServicesFailedMessage',
    'arEntryUnsupportedTitle',
    'arEntryUnsupportedMessage',
    'arEntryServicesNeededTitle',
    'arEntryServicesNeededMessage',
    'arEntryAccuracyTitle',
    'arEntryAccuracyMessageIos',
    'arEntryAccuracyMessageAndroid',
    'arEntryGotIt',
    'arCancel',
    'arSkip',
    'arScan',
    'arRestart',
    'arStarting',
    'arStartFailedTitle',
    'arStartFailedMessage',
    'arStoppedTitle',
    'arStoppedMessage',
    'arScanningProgress',
    'arStartPosition',
    'arInstruction',
    'arLookAtScanned',
    'arRestartOffer',
    'arSlowDown',
    'arLowLight',
    'arLowDetail',
    'arMoveSlowly',
    'arSuccess',
    'arSceneReady',
    'catalogTitle',
    'catalogBack',
    'guideTitle',
    'guideSectionDesigns',
    'guideSectionScans',
    'guideEmptyTitle',
    'guideEmptyHint',
    'guidePosition',
    'guidePrevious',
    'guideNext',
    'guidePlay',
    'guidePause',
    'guideReplay',
    'guideFullScreen',
    'guideClose',
    'guideVideoPosition',
    'guideVideoLabel',
    'guideVideoPlaying',
    'guideVideoPaused',
    'guideVideoFinished',
    'guideTopicAnnouncement',
    'catalogComingSoon',
    'catalogNoCategories',
    'catalogEmptyTitle',
    'catalogEmptyHint',
    'catalogStillOffline',
    'catalogFilter',
    'catalogFilterAny',
    'catalogSelectAll',
    'catalogClearAll',
    'catalogShow',
    'catalogSave',
    'catalogChip',
    'catalogFilterEmptyTitle',
    'catalogFilterEmptyHint',
    'catalogTapToRetry',
    'catalogOfflineDownload',
    'catalogNoSpace',
    'catalogReplaceUnavailableTitle',
    'catalogReplaceUnavailableHint',
    'catalogA11yDownloadRequired',
    'catalogA11yDownloading',
    'catalogA11yPercent',
    'catalogA11yFailed',
    'catalogA11yRetry',
    'catalogA11yComingSoon',
    'catalogA11yTypeSelected',
    'catalogA11yTypeAny',
    'catalogA11yRemoveFilter',
    'catalogA11yTagCount',
    'catalogA11yResults',
    'arStoppedWithItemsMessage',
    'editorSave',
    'editorTakePhoto',
    'editorAddItem',
    'editorRecordVideo',
    'editorRemoveItem',
    'editorPlaceItem',
    'editorDeleteItem',
    'editorDone',
    'editorReplaceItem',
    'editorPlaceHint',
    'editorHintFloor',
    'editorHintWall',
    'editorHintCeiling',
    'editorAdding',
    'editorAddFailed',
    'editorReturnToStart',
    'editorDiscardTitle',
    'editorDiscardMessage',
    'editorDiscard',
    'editorDeleteBaseTitle',
    'editorDeleteBaseMessage',
    'editorDelete',
    'editorA11ySurfaceFits',
    'editorA11ySurfaceDoesNotFit',
    'editorA11yPending',
    'editorA11yPlaced',
    'editorA11ySelected',
    'editorA11yCleared',
    'editorA11yRemoved',
    'editorTipAdd',
    'editorTipSave',
    'editorTipCapture',
    'editorTipRemove',
    'editorTipConfirm',
    'editorTipReplace',
    'editorTipNext',
    'editorTipStart',
    'consentTitle',
    'consentCollected',
    'consentNotCollected',
    'consentChangeLater',
    'consentAllow',
    'consentDeny',
    'consentSaveFailedTitle',
    'consentSaveFailedMessage',
    'consentSaveFailedAction',
    'introTitle',
    'introPointPlace',
    'introPointBrowse',
    'introPointSave',
    'onboardingContinue',
    'onboardingSkip',
    'tipsTitle',
    'tipsLight',
    'tipsObstacles',
    'privacyTitle',
    'privacySwitch',
    'privacyCollected',
    'privacyNotCollected',
    'privacyOffNote',
    'privacySaveFailedOn',
    'privacySaveFailedOff',
    'lengthMeters',
    'lengthFeetInches',
    'scanTipsTitle',
    'scanTipLight',
    'scanTipCloseDoors',
    'scanTipCenter',
    'scanStart',
    'scanCancel',
    'scanGetScan',
    'scanFirstWall',
    'scanTooClose',
    'scanTooFar',
    'scanStartFailedTitle',
    'scanStartFailedMessage',
    'scanInterruptedTitle',
    'scanInterruptedMessage',
    'scanProcessing',
    'scanProcessingFailedTitle',
    'scanProcessingFailedMessage',
    'scanRestart',
    'scanClose',
    'scanPreviewTitle',
    'scanDone',
    'scanWallHeight',
    'scanPlanLabel',
    'scanPlanWalls',
    'scanPlanDoors',
    'scanPlanWindows',
    'scanDiscardTitle',
    'scanDiscardMessage',
    'scanDiscard',
    'scanNameTitle',
    'scanNameMessage',
    'scanNameClear',
    'scanSave',
    'scanNameLength',
    'scanSaveNoSpace',
    'scanSaveFailed',
    'lengthInches',
    'scanTipWalk',
    'scanTipAim',
    'scanCancelScan',
    'scanCancelOpening',
    'scanMarkCorner',
    'scanCloseRoom',
    'scanUndo',
    'scanUndoCorner',
    'scanStepFindFloor',
    'scanStepCorner',
    'scanStepClose',
    'scanReadyToClose',
    'scanStepDoor',
    'scanStepWindow',
    'scanStepOpening',
    'scanStepOpposite',
    'scanThreeCorners',
    'scanWallsCross',
    'scanNotOnWall',
    'scanOpeningTooSmall',
    'scanOpeningsRemoved',
    'scanFloorFound',
    'scanCornerMarked',
    'scanWallLength',
    'scanOutlineReady',
    'scanHeightField',
    'scanHeightRange',
    'scanHeightLowerThanOpenings',
    'scanAddOpening',
    'scanFinish',
    'scanDoor',
    'scanWindow',
    'scanOpening',
    'scanOpeningRow',
    'scanSizeMetric',
    'scanSizeImperial',
    'scanWidth',
    'scanHeight',
    'scanSillHeight',
    'scanDelete',
    'scanOpeningWrongSize',
    'scanOpeningDoesNotFit',
    'scanOpeningOverlaps',
    'scanOpeningTooTall',
    'scanDiscardCorners',
    'scanKeepScanning',
    'scanUnitMeters',
    'scanUnitFeet',
    'scanUnitInches',
    'scanFieldMeters',
    'scanFieldFeet',
    'scanFieldInches',
  };

  @override
  String get appTitle => pseudo(super.appTitle);
  @override
  String get galleryTitleDesigns => pseudo(super.galleryTitleDesigns);
  @override
  String get galleryTitleScans => pseudo(super.galleryTitleScans);
  @override
  String get galleryTabDesigns => pseudo(super.galleryTabDesigns);
  @override
  String get galleryTabScans => pseudo(super.galleryTabScans);
  @override
  String galleryItemCount(int count, String formatted) =>
      pseudo(super.galleryItemCount(count, formatted));
  @override
  String get galleryRetry => pseudo(super.galleryRetry);
  @override
  String get galleryGroup7 => pseudo(super.galleryGroup7);
  @override
  String get galleryGroup30 => pseudo(super.galleryGroup30);
  @override
  String get galleryGroupOlder => pseudo(super.galleryGroupOlder);
  @override
  String get galleryEmptyDesignsTitle => pseudo(super.galleryEmptyDesignsTitle);
  @override
  String get galleryEmptyDesignsHint => pseudo(super.galleryEmptyDesignsHint);
  @override
  String get galleryEmptyScansTitle => pseudo(super.galleryEmptyScansTitle);
  @override
  String get galleryEmptyScansHint => pseudo(super.galleryEmptyScansHint);
  @override
  String get galleryErrorDesigns => pseudo(super.galleryErrorDesigns);
  @override
  String get galleryErrorScans => pseudo(super.galleryErrorScans);
  @override
  String get galleryRefreshFailedDesigns =>
      pseudo(super.galleryRefreshFailedDesigns);
  @override
  String get galleryRefreshFailedScans =>
      pseudo(super.galleryRefreshFailedScans);
  @override
  String get galleryLoading => pseudo(super.galleryLoading);
  @override
  String galleryCardLabel(String name, String date) =>
      pseudo(super.galleryCardLabel(name, date));
  @override
  String get galleryAdd => pseudo(super.galleryAdd);
  @override
  String get galleryAddDesign => pseudo(super.galleryAddDesign);
  @override
  String get galleryAddScan => pseudo(super.galleryAddScan);
  @override
  String get galleryStarting => pseudo(super.galleryStarting);
  @override
  String get galleryBack => pseudo(super.galleryBack);
  @override
  String get galleryComingSoonTitle => pseudo(super.galleryComingSoonTitle);
  @override
  String get galleryComingSoonMessage => pseudo(super.galleryComingSoonMessage);
  @override
  String get galleryGuide => pseudo(super.galleryGuide);
  @override
  String get galleryMore => pseudo(super.galleryMore);
  @override
  String get galleryViewGrid => pseudo(super.galleryViewGrid);
  @override
  String get galleryViewList => pseudo(super.galleryViewList);
  @override
  String get gallerySearch => pseudo(super.gallerySearch);
  @override
  String get galleryCancel => pseudo(super.galleryCancel);
  @override
  String get galleryClearSearch => pseudo(super.galleryClearSearch);
  @override
  String get galleryNoResultsDesigns => pseudo(super.galleryNoResultsDesigns);
  @override
  String get galleryNoResultsScans => pseudo(super.galleryNoResultsScans);
  @override
  String get galleryNoResultsHint => pseudo(super.galleryNoResultsHint);
  @override
  String gallerySearchCount(int total, String matched, String totalText) =>
      pseudo(super.gallerySearchCount(total, matched, totalText));
  @override
  String get galleryCheckingAr => pseudo(super.galleryCheckingAr);
  @override
  String get galleryDone => pseudo(super.galleryDone);
  @override
  String get gallerySelectItems => pseudo(super.gallerySelectItems);
  @override
  String get galleryDelete => pseudo(super.galleryDelete);
  @override
  String get galleryDeleteAll => pseudo(super.galleryDeleteAll);
  @override
  String gallerySelectedCount(int count, String number) =>
      pseudo(super.gallerySelectedCount(count, number));
  @override
  String galleryDeleteSelectedDesigns(int count, String number) =>
      pseudo(super.galleryDeleteSelectedDesigns(count, number));
  @override
  String galleryDeleteAllDesigns(int count, String number) =>
      pseudo(super.galleryDeleteAllDesigns(count, number));
  @override
  String galleryDeleteFoundDesigns(int count, String number) =>
      pseudo(super.galleryDeleteFoundDesigns(count, number));
  @override
  String galleryDeleteFailedDesigns(int count, String number) =>
      pseudo(super.galleryDeleteFailedDesigns(count, number));
  @override
  String galleryDeleteSelectedScans(int count, String number) =>
      pseudo(super.galleryDeleteSelectedScans(count, number));
  @override
  String galleryDeleteAllScans(int count, String number) =>
      pseudo(super.galleryDeleteAllScans(count, number));
  @override
  String galleryDeleteFoundScans(int count, String number) =>
      pseudo(super.galleryDeleteFoundScans(count, number));
  @override
  String galleryDeleteFailedScans(int count, String number) =>
      pseudo(super.galleryDeleteFailedScans(count, number));
  @override
  String galleryDeleteMessage(int count) =>
      pseudo(super.galleryDeleteMessage(count));
  @override
  String galleryDeleteFoundMessage(int count) =>
      pseudo(super.galleryDeleteFoundMessage(count));
  @override
  String get connectionLostBanner => pseudo(super.connectionLostBanner);
  @override
  String get connectionRestoredBanner => pseudo(super.connectionRestoredBanner);
  @override
  String get stateOfflineTitle => pseudo(super.stateOfflineTitle);
  @override
  String get stateOfflineMessage => pseudo(super.stateOfflineMessage);
  @override
  String get stateErrorTitle => pseudo(super.stateErrorTitle);
  @override
  String get stateErrorMessage => pseudo(super.stateErrorMessage);
  @override
  String get stateRetry => pseudo(super.stateRetry);
  @override
  String get splashSkip => pseudo(super.splashSkip);
  @override
  String get launchLoading => pseudo(super.launchLoading);
  @override
  String get launchErrorMessage => pseudo(super.launchErrorMessage);
  @override
  String get launchOfflineMessage => pseudo(super.launchOfflineMessage);
  @override
  String get launchContinue => pseudo(super.launchContinue);
  @override
  String get launchStillOffline => pseudo(super.launchStillOffline);
  @override
  String get updateAction => pseudo(super.updateAction);
  @override
  String get updateLater => pseudo(super.updateLater);
  @override
  String get updateRequiredTitle => pseudo(super.updateRequiredTitle);
  @override
  String get updateRequiredMessage => pseudo(super.updateRequiredMessage);
  @override
  String get updateAvailableTitle => pseudo(super.updateAvailableTitle);
  @override
  String get updateAvailableMessage => pseudo(super.updateAvailableMessage);
  @override
  String get updateStoreCouldNotOpen => pseudo(super.updateStoreCouldNotOpen);
  @override
  String get updateInstallFromTestChannel =>
      pseudo(super.updateInstallFromTestChannel);
  @override
  String get cameraExplanationTitle => pseudo(super.cameraExplanationTitle);
  @override
  String get cameraExplanationMessage => pseudo(super.cameraExplanationMessage);
  @override
  String get cameraExplanationMessageNoScans =>
      pseudo(super.cameraExplanationMessageNoScans);
  @override
  String get cameraContinue => pseudo(super.cameraContinue);
  @override
  String get cameraSettingsTitle => pseudo(super.cameraSettingsTitle);
  @override
  String get cameraSettingsMessage => pseudo(super.cameraSettingsMessage);
  @override
  String get cameraSettingsMessageScan =>
      pseudo(super.cameraSettingsMessageScan);
  @override
  String get cameraCancel => pseudo(super.cameraCancel);
  @override
  String get cameraOpenSettings => pseudo(super.cameraOpenSettings);
  @override
  String get cameraSettingsFailedTitle =>
      pseudo(super.cameraSettingsFailedTitle);
  @override
  String get cameraSettingsFailedMessageIos =>
      pseudo(super.cameraSettingsFailedMessageIos);
  @override
  String get cameraSettingsFailedMessageAndroid =>
      pseudo(super.cameraSettingsFailedMessageAndroid);
  @override
  String get cameraRestrictedTitle => pseudo(super.cameraRestrictedTitle);
  @override
  String get cameraRestrictedMessage => pseudo(super.cameraRestrictedMessage);
  @override
  String get cameraOk => pseudo(super.cameraOk);
  @override
  String get arEntryClose => pseudo(super.arEntryClose);
  @override
  String get arEntryOk => pseudo(super.arEntryOk);
  @override
  String get arEntryOfflineMessage => pseudo(super.arEntryOfflineMessage);
  @override
  String get arEntryServicesOfflineMessage =>
      pseudo(super.arEntryServicesOfflineMessage);
  @override
  String get arEntryCheckFailedMessage =>
      pseudo(super.arEntryCheckFailedMessage);
  @override
  String get arEntryServicesFailedMessage =>
      pseudo(super.arEntryServicesFailedMessage);
  @override
  String get arEntryUnsupportedTitle => pseudo(super.arEntryUnsupportedTitle);
  @override
  String get arEntryUnsupportedMessage =>
      pseudo(super.arEntryUnsupportedMessage);
  @override
  String get arEntryServicesNeededTitle =>
      pseudo(super.arEntryServicesNeededTitle);
  @override
  String get arEntryServicesNeededMessage =>
      pseudo(super.arEntryServicesNeededMessage);
  @override
  String get arEntryAccuracyTitle => pseudo(super.arEntryAccuracyTitle);
  @override
  String get arEntryAccuracyMessageIos =>
      pseudo(super.arEntryAccuracyMessageIos);
  @override
  String get arEntryAccuracyMessageAndroid =>
      pseudo(super.arEntryAccuracyMessageAndroid);
  @override
  String get arEntryGotIt => pseudo(super.arEntryGotIt);
  @override
  String get arCancel => pseudo(super.arCancel);
  @override
  String get arSkip => pseudo(super.arSkip);
  @override
  String get arScan => pseudo(super.arScan);
  @override
  String get arRestart => pseudo(super.arRestart);
  @override
  String get arStarting => pseudo(super.arStarting);
  @override
  String get arStartFailedTitle => pseudo(super.arStartFailedTitle);
  @override
  String get arStartFailedMessage => pseudo(super.arStartFailedMessage);
  @override
  String get arStoppedTitle => pseudo(super.arStoppedTitle);
  @override
  String get arStoppedMessage => pseudo(super.arStoppedMessage);
  @override
  String arScanningProgress(int percent) =>
      pseudo(super.arScanningProgress(percent));
  @override
  String get arStartPosition => pseudo(super.arStartPosition);
  @override
  String get arInstruction => pseudo(super.arInstruction);
  @override
  String get arLookAtScanned => pseudo(super.arLookAtScanned);
  @override
  String get arRestartOffer => pseudo(super.arRestartOffer);
  @override
  String get arSlowDown => pseudo(super.arSlowDown);
  @override
  String get arLowLight => pseudo(super.arLowLight);
  @override
  String get arLowDetail => pseudo(super.arLowDetail);
  @override
  String get arMoveSlowly => pseudo(super.arMoveSlowly);
  @override
  String get arSuccess => pseudo(super.arSuccess);
  @override
  String get arSceneReady => pseudo(super.arSceneReady);
  @override
  String get catalogTitle => pseudo(super.catalogTitle);
  @override
  String get catalogBack => pseudo(super.catalogBack);

  @override
  String get guideTitle => pseudo(super.guideTitle);

  @override
  String get guideSectionDesigns => pseudo(super.guideSectionDesigns);

  @override
  String get guideSectionScans => pseudo(super.guideSectionScans);

  @override
  String get guideEmptyTitle => pseudo(super.guideEmptyTitle);

  @override
  String get guideEmptyHint => pseudo(super.guideEmptyHint);

  @override
  String guidePosition(String current, String total) =>
      pseudo(super.guidePosition(current, total));

  @override
  String get guidePrevious => pseudo(super.guidePrevious);

  @override
  String get guideNext => pseudo(super.guideNext);

  @override
  String get guidePlay => pseudo(super.guidePlay);

  @override
  String get guidePause => pseudo(super.guidePause);

  @override
  String get guideReplay => pseudo(super.guideReplay);

  @override
  String get guideFullScreen => pseudo(super.guideFullScreen);

  @override
  String get guideClose => pseudo(super.guideClose);

  @override
  String get guideVideoPosition => pseudo(super.guideVideoPosition);

  @override
  String guideVideoLabel(String title) => pseudo(super.guideVideoLabel(title));

  @override
  String get guideVideoPlaying => pseudo(super.guideVideoPlaying);

  @override
  String get guideVideoPaused => pseudo(super.guideVideoPaused);

  @override
  String get guideVideoFinished => pseudo(super.guideVideoFinished);

  @override
  String guideTopicAnnouncement(String title, String current, String total) =>
      pseudo(super.guideTopicAnnouncement(title, current, total));
  @override
  String get catalogComingSoon => pseudo(super.catalogComingSoon);
  @override
  String get catalogNoCategories => pseudo(super.catalogNoCategories);
  @override
  String get catalogEmptyTitle => pseudo(super.catalogEmptyTitle);
  @override
  String get catalogEmptyHint => pseudo(super.catalogEmptyHint);
  @override
  String get catalogStillOffline => pseudo(super.catalogStillOffline);
  @override
  String get catalogFilter => pseudo(super.catalogFilter);
  @override
  String get catalogFilterAny => pseudo(super.catalogFilterAny);
  @override
  String get catalogSelectAll => pseudo(super.catalogSelectAll);
  @override
  String get catalogClearAll => pseudo(super.catalogClearAll);
  @override
  String catalogShow(String count) => pseudo(super.catalogShow(count));
  @override
  String get catalogSave => pseudo(super.catalogSave);
  @override
  String catalogChip(String type, String value) =>
      pseudo(super.catalogChip(type, value));
  @override
  String get catalogFilterEmptyTitle => pseudo(super.catalogFilterEmptyTitle);
  @override
  String get catalogFilterEmptyHint => pseudo(super.catalogFilterEmptyHint);
  @override
  String get catalogTapToRetry => pseudo(super.catalogTapToRetry);
  @override
  String get catalogOfflineDownload => pseudo(super.catalogOfflineDownload);
  @override
  String get catalogNoSpace => pseudo(super.catalogNoSpace);
  @override
  String get catalogReplaceUnavailableTitle =>
      pseudo(super.catalogReplaceUnavailableTitle);
  @override
  String get catalogReplaceUnavailableHint =>
      pseudo(super.catalogReplaceUnavailableHint);
  @override
  String catalogA11yDownloadRequired(String name) =>
      pseudo(super.catalogA11yDownloadRequired(name));
  @override
  String catalogA11yDownloading(String name) =>
      pseudo(super.catalogA11yDownloading(name));
  @override
  String catalogA11yPercent(String percent) =>
      pseudo(super.catalogA11yPercent(percent));
  @override
  String catalogA11yFailed(String name) =>
      pseudo(super.catalogA11yFailed(name));
  @override
  String get catalogA11yRetry => pseudo(super.catalogA11yRetry);
  @override
  String catalogA11yComingSoon(String name) =>
      pseudo(super.catalogA11yComingSoon(name));
  @override
  String catalogA11yTypeSelected(String type, int count, String number) =>
      pseudo(super.catalogA11yTypeSelected(type, count, number));
  @override
  String catalogA11yTypeAny(String type) =>
      pseudo(super.catalogA11yTypeAny(type));
  @override
  String catalogA11yRemoveFilter(String type, String value) =>
      pseudo(super.catalogA11yRemoveFilter(type, value));
  @override
  String catalogA11yTagCount(int count, String number) =>
      pseudo(super.catalogA11yTagCount(count, number));
  @override
  String catalogA11yResults(int count, String number) =>
      pseudo(super.catalogA11yResults(count, number));
  @override
  String get consentTitle => pseudo(super.consentTitle);
  @override
  String get consentCollected => pseudo(super.consentCollected);
  @override
  String get consentNotCollected => pseudo(super.consentNotCollected);
  @override
  String get consentChangeLater => pseudo(super.consentChangeLater);
  @override
  String get consentAllow => pseudo(super.consentAllow);
  @override
  String get consentDeny => pseudo(super.consentDeny);
  @override
  String get consentSaveFailedTitle => pseudo(super.consentSaveFailedTitle);
  @override
  String get consentSaveFailedMessage => pseudo(super.consentSaveFailedMessage);
  @override
  String get consentSaveFailedAction => pseudo(super.consentSaveFailedAction);
  @override
  String get introTitle => pseudo(super.introTitle);
  @override
  String get introPointPlace => pseudo(super.introPointPlace);
  @override
  String get introPointBrowse => pseudo(super.introPointBrowse);
  @override
  String get introPointSave => pseudo(super.introPointSave);
  @override
  String get onboardingContinue => pseudo(super.onboardingContinue);
  @override
  String get onboardingSkip => pseudo(super.onboardingSkip);
  @override
  String get tipsTitle => pseudo(super.tipsTitle);
  @override
  String get tipsLight => pseudo(super.tipsLight);
  @override
  String get tipsObstacles => pseudo(super.tipsObstacles);
  @override
  String get privacyTitle => pseudo(super.privacyTitle);
  @override
  String get privacySwitch => pseudo(super.privacySwitch);
  @override
  String get privacyCollected => pseudo(super.privacyCollected);
  @override
  String get privacyNotCollected => pseudo(super.privacyNotCollected);
  @override
  String get privacyOffNote => pseudo(super.privacyOffNote);
  @override
  String get privacySaveFailedOn => pseudo(super.privacySaveFailedOn);
  @override
  String get privacySaveFailedOff => pseudo(super.privacySaveFailedOff);
  @override
  String get arStoppedWithItemsMessage =>
      pseudo(super.arStoppedWithItemsMessage);
  @override
  String get editorSave => pseudo(super.editorSave);
  @override
  String get editorTakePhoto => pseudo(super.editorTakePhoto);
  @override
  String get editorAddItem => pseudo(super.editorAddItem);
  @override
  String get editorRecordVideo => pseudo(super.editorRecordVideo);
  @override
  String get editorRemoveItem => pseudo(super.editorRemoveItem);
  @override
  String get editorPlaceItem => pseudo(super.editorPlaceItem);
  @override
  String get editorDeleteItem => pseudo(super.editorDeleteItem);
  @override
  String get editorDone => pseudo(super.editorDone);
  @override
  String get editorReplaceItem => pseudo(super.editorReplaceItem);
  @override
  String get editorPlaceHint => pseudo(super.editorPlaceHint);
  @override
  String get editorHintFloor => pseudo(super.editorHintFloor);
  @override
  String get editorHintWall => pseudo(super.editorHintWall);
  @override
  String get editorHintCeiling => pseudo(super.editorHintCeiling);
  @override
  String get editorAdding => pseudo(super.editorAdding);
  @override
  String get editorAddFailed => pseudo(super.editorAddFailed);
  @override
  String get editorReturnToStart => pseudo(super.editorReturnToStart);
  @override
  String get editorDiscardTitle => pseudo(super.editorDiscardTitle);
  @override
  String get editorDiscardMessage => pseudo(super.editorDiscardMessage);
  @override
  String get editorDiscard => pseudo(super.editorDiscard);
  @override
  String get editorDeleteBaseTitle => pseudo(super.editorDeleteBaseTitle);
  @override
  String editorDeleteBaseMessage(int count) =>
      pseudo(super.editorDeleteBaseMessage(count));
  @override
  String get editorDelete => pseudo(super.editorDelete);
  @override
  String get editorA11ySurfaceFits => pseudo(super.editorA11ySurfaceFits);
  @override
  String editorA11ySurfaceDoesNotFit(String hint) =>
      pseudo(super.editorA11ySurfaceDoesNotFit(hint));
  @override
  String editorA11yPending(String name, String message) =>
      pseudo(super.editorA11yPending(name, message));
  @override
  String editorA11yPlaced(String name) => pseudo(super.editorA11yPlaced(name));
  @override
  String editorA11ySelected(String name) =>
      pseudo(super.editorA11ySelected(name));
  @override
  String get editorA11yCleared => pseudo(super.editorA11yCleared);
  @override
  String editorA11yRemoved(String name) =>
      pseudo(super.editorA11yRemoved(name));
  @override
  String get editorTipAdd => pseudo(super.editorTipAdd);
  @override
  String get editorTipSave => pseudo(super.editorTipSave);
  @override
  String get editorTipCapture => pseudo(super.editorTipCapture);
  @override
  String get editorTipRemove => pseudo(super.editorTipRemove);
  @override
  String get editorTipConfirm => pseudo(super.editorTipConfirm);
  @override
  String get editorTipReplace => pseudo(super.editorTipReplace);
  @override
  String get editorTipNext => pseudo(super.editorTipNext);
  @override
  String get editorTipStart => pseudo(super.editorTipStart);
  @override
  String lengthMeters(String value) => pseudo(super.lengthMeters(value));
  @override
  String lengthFeetInches(String feet, String inches) =>
      pseudo(super.lengthFeetInches(feet, inches));
  @override
  String get scanTipsTitle => pseudo(super.scanTipsTitle);
  @override
  String get scanTipLight => pseudo(super.scanTipLight);
  @override
  String get scanTipCloseDoors => pseudo(super.scanTipCloseDoors);
  @override
  String get scanTipCenter => pseudo(super.scanTipCenter);
  @override
  String get scanStart => pseudo(super.scanStart);
  @override
  String get scanCancel => pseudo(super.scanCancel);
  @override
  String get scanGetScan => pseudo(super.scanGetScan);
  @override
  String get scanFirstWall => pseudo(super.scanFirstWall);
  @override
  String get scanTooClose => pseudo(super.scanTooClose);
  @override
  String get scanTooFar => pseudo(super.scanTooFar);
  @override
  String get scanStartFailedTitle => pseudo(super.scanStartFailedTitle);
  @override
  String get scanStartFailedMessage => pseudo(super.scanStartFailedMessage);
  @override
  String get scanInterruptedTitle => pseudo(super.scanInterruptedTitle);
  @override
  String get scanInterruptedMessage => pseudo(super.scanInterruptedMessage);
  @override
  String get scanProcessing => pseudo(super.scanProcessing);
  @override
  String get scanProcessingFailedTitle =>
      pseudo(super.scanProcessingFailedTitle);
  @override
  String get scanProcessingFailedMessage =>
      pseudo(super.scanProcessingFailedMessage);
  @override
  String get scanRestart => pseudo(super.scanRestart);
  @override
  String get scanClose => pseudo(super.scanClose);
  @override
  String get scanPreviewTitle => pseudo(super.scanPreviewTitle);
  @override
  String get scanDone => pseudo(super.scanDone);
  @override
  String scanWallHeight(String height) => pseudo(super.scanWallHeight(height));
  @override
  String scanPlanLabel(String walls, String doors, String windows) =>
      pseudo(super.scanPlanLabel(walls, doors, windows));
  @override
  String scanPlanWalls(int count, String number) =>
      pseudo(super.scanPlanWalls(count, number));
  @override
  String scanPlanDoors(int count, String number) =>
      pseudo(super.scanPlanDoors(count, number));
  @override
  String scanPlanWindows(int count, String number) =>
      pseudo(super.scanPlanWindows(count, number));
  @override
  String get scanDiscardTitle => pseudo(super.scanDiscardTitle);
  @override
  String get scanDiscardMessage => pseudo(super.scanDiscardMessage);
  @override
  String get scanDiscard => pseudo(super.scanDiscard);
  @override
  String get scanNameTitle => pseudo(super.scanNameTitle);
  @override
  String get scanNameMessage => pseudo(super.scanNameMessage);
  @override
  String get scanNameClear => pseudo(super.scanNameClear);
  @override
  String get scanSave => pseudo(super.scanSave);
  @override
  String get scanNameLength => pseudo(super.scanNameLength);
  @override
  String get scanSaveNoSpace => pseudo(super.scanSaveNoSpace);
  @override
  String get scanSaveFailed => pseudo(super.scanSaveFailed);
  @override
  String lengthInches(String inches) => pseudo(super.lengthInches(inches));
  @override
  String get scanTipWalk => pseudo(super.scanTipWalk);
  @override
  String get scanTipAim => pseudo(super.scanTipAim);
  @override
  String get scanCancelScan => pseudo(super.scanCancelScan);
  @override
  String get scanCancelOpening => pseudo(super.scanCancelOpening);
  @override
  String get scanMarkCorner => pseudo(super.scanMarkCorner);
  @override
  String get scanCloseRoom => pseudo(super.scanCloseRoom);
  @override
  String get scanUndo => pseudo(super.scanUndo);
  @override
  String get scanUndoCorner => pseudo(super.scanUndoCorner);
  @override
  String get scanStepFindFloor => pseudo(super.scanStepFindFloor);
  @override
  String get scanStepCorner => pseudo(super.scanStepCorner);
  @override
  String get scanStepClose => pseudo(super.scanStepClose);
  @override
  String get scanReadyToClose => pseudo(super.scanReadyToClose);
  @override
  String get scanStepDoor => pseudo(super.scanStepDoor);
  @override
  String get scanStepWindow => pseudo(super.scanStepWindow);
  @override
  String get scanStepOpening => pseudo(super.scanStepOpening);
  @override
  String get scanStepOpposite => pseudo(super.scanStepOpposite);
  @override
  String get scanThreeCorners => pseudo(super.scanThreeCorners);
  @override
  String get scanWallsCross => pseudo(super.scanWallsCross);
  @override
  String get scanNotOnWall => pseudo(super.scanNotOnWall);
  @override
  String get scanOpeningTooSmall => pseudo(super.scanOpeningTooSmall);
  @override
  String get scanOpeningsRemoved => pseudo(super.scanOpeningsRemoved);
  @override
  String get scanFloorFound => pseudo(super.scanFloorFound);
  @override
  String scanCornerMarked(String number) =>
      pseudo(super.scanCornerMarked(number));
  @override
  String scanWallLength(String length) => pseudo(super.scanWallLength(length));
  @override
  String get scanOutlineReady => pseudo(super.scanOutlineReady);
  @override
  String get scanHeightField => pseudo(super.scanHeightField);
  @override
  String scanHeightRange(String min, String max) =>
      pseudo(super.scanHeightRange(min, max));
  @override
  String get scanHeightLowerThanOpenings =>
      pseudo(super.scanHeightLowerThanOpenings);
  @override
  String get scanAddOpening => pseudo(super.scanAddOpening);
  @override
  String get scanFinish => pseudo(super.scanFinish);
  @override
  String get scanDoor => pseudo(super.scanDoor);
  @override
  String get scanWindow => pseudo(super.scanWindow);
  @override
  String get scanOpening => pseudo(super.scanOpening);
  @override
  String scanOpeningRow(String type, String size) =>
      pseudo(super.scanOpeningRow(type, size));
  @override
  String scanSizeMetric(String width, String height) =>
      pseudo(super.scanSizeMetric(width, height));
  @override
  String scanSizeImperial(String width, String height) =>
      pseudo(super.scanSizeImperial(width, height));
  @override
  String get scanWidth => pseudo(super.scanWidth);
  @override
  String get scanHeight => pseudo(super.scanHeight);
  @override
  String get scanSillHeight => pseudo(super.scanSillHeight);
  @override
  String get scanDelete => pseudo(super.scanDelete);
  @override
  String get scanOpeningWrongSize => pseudo(super.scanOpeningWrongSize);
  @override
  String get scanOpeningDoesNotFit => pseudo(super.scanOpeningDoesNotFit);
  @override
  String get scanOpeningOverlaps => pseudo(super.scanOpeningOverlaps);
  @override
  String get scanOpeningTooTall => pseudo(super.scanOpeningTooTall);
  @override
  String get scanDiscardCorners => pseudo(super.scanDiscardCorners);
  @override
  String get scanKeepScanning => pseudo(super.scanKeepScanning);
  @override
  String get scanUnitMeters => pseudo(super.scanUnitMeters);
  @override
  String get scanUnitFeet => pseudo(super.scanUnitFeet);
  @override
  String get scanUnitInches => pseudo(super.scanUnitInches);
  @override
  String scanFieldMeters(String name) => pseudo(super.scanFieldMeters(name));
  @override
  String scanFieldFeet(String name) => pseudo(super.scanFieldFeet(name));
  @override
  String scanFieldInches(String name) => pseudo(super.scanFieldInches(name));
}

class PseudoLocalizationsDelegate
    extends LocalizationsDelegate<AppLocalizations> {
  const PseudoLocalizationsDelegate();

  @override
  bool isSupported(Locale locale) => true;

  @override
  Future<AppLocalizations> load(Locale locale) async =>
      PseudoAppLocalizations();

  @override
  bool shouldReload(PseudoLocalizationsDelegate old) => false;
}

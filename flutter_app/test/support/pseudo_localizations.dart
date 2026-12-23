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
    'galleryTitle',
    'galleryItemCount',
    'galleryEmptyTitle',
    'galleryEmptyMessage',
    'galleryErrorTitle',
    'galleryErrorMessage',
    'galleryRetry',
    'galleryRefreshFailed',
    'galleryGroup7',
    'galleryGroup30',
    'galleryGroupOlder',
    'galleryCardLabel',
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
  };

  @override
  String get appTitle => pseudo(super.appTitle);
  @override
  String get galleryTitle => pseudo(super.galleryTitle);
  @override
  String galleryItemCount(int count, String formatted) =>
      pseudo(super.galleryItemCount(count, formatted));
  @override
  String get galleryEmptyTitle => pseudo(super.galleryEmptyTitle);
  @override
  String get galleryEmptyMessage => pseudo(super.galleryEmptyMessage);
  @override
  String get galleryErrorTitle => pseudo(super.galleryErrorTitle);
  @override
  String get galleryErrorMessage => pseudo(super.galleryErrorMessage);
  @override
  String get galleryRetry => pseudo(super.galleryRetry);
  @override
  String get galleryRefreshFailed => pseudo(super.galleryRefreshFailed);
  @override
  String get galleryGroup7 => pseudo(super.galleryGroup7);
  @override
  String get galleryGroup30 => pseudo(super.galleryGroup30);
  @override
  String get galleryGroupOlder => pseudo(super.galleryGroupOlder);
  @override
  String galleryCardLabel(String name, String date) =>
      pseudo(super.galleryCardLabel(name, date));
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

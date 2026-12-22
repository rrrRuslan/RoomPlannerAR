import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/features/launch/domain/store_link.dart';
import 'package:room_planner_ar/features/launch/domain/update_decision.dart';

const _id = '1234567890';

List<String> _links(String? configured, {String id = _id}) => [
  for (final u in storeLinksFor(
    client: ClientKind.flutterIos,
    configured: configured,
    appStoreId: id,
  ))
    u.toString(),
];

void main() {
  const standard = 'https://apps.apple.com/app/id$_id';

  test('appLaunch_updateActionOpensTheStorePage_allowedLinkFormsOnIos', () {
    for (final link in [
      'https://apps.apple.com/app/id$_id',
      'https://apps.apple.com/us/app/roomplannerar/id$_id',
      'itms-apps://apps.apple.com/us/app/roomplannerar/id$_id',
      'https://apps.apple.com/id$_id',
    ]) {
      expect(_links(link), [link, standard], reason: link);
    }
  });

  test('appLaunch_updateActionOpensTheStorePage_disallowedLinkIsReplacedByTheStandardPage', () {
    for (final link in [
      'http://example.com/app',
      'http://apps.apple.com/app/id$_id',
      'intent://apps.apple.com/app/id$_id#Intent;end',
      'https://apps.apple.com.evil.com/app/id$_id',
      'https://user@apps.apple.com/app/id$_id',
      'https://apps.apple.com:444/app/id$_id',
      'https://apps.apple.com/app/id$_id?x=1',
      'https://apps.apple.com/app/id$_id#frag',
      'https://apps.apple.com/app/id$_id ',
      'https://APPS.apple.com/app/id$_id',
      'market://details?id=com.roomplannerar.native',
      'https://apps.apple.com/%2e%2e/app/id$_id',
      'https://apps.apple.com/us%2Fx/app/id$_id',
      'https://apps.apple.com/../id$_id',
      'https://apps.apple.com/./id$_id',
      'https://apps.apple.com/us/../app/id$_id',
      '',
    ]) {
      expect(_links(link), [standard], reason: link);
    }
  });

  test(
    'appLaunch_updateActionOpensTheStorePage_linkToAnotherAppIsReplaced',
    () {
      expect(_links('https://apps.apple.com/app/id999'), [standard]);
      expect(_links('https://apps.apple.com/app/id${_id}0'), [standard]);
      expect(_links('https://apps.apple.com/app/x$_id'), [standard]);
    },
  );

  test(
    'appLaunch_updateActionOpensTheStorePage_absentLinkUsesTheStandardPage',
    () {
      expect(_links(null), [standard]);
    },
  );

  test(
    'appLaunch_updateActionOpensTheStorePage_unknownAppStoreIdGivesNoLinks',
    () {
      expect(_links('https://apps.apple.com/app/id1', id: ''), isEmpty);
    },
  );

  test(
    'appLaunch_updateActionOpensTheStorePage_flutterAndroidNeverHasLinks',
    () {
      expect(
        storeLinksFor(
          client: ClientKind.flutterAndroid,
          configured: 'https://play.google.com/store/apps/details?id=com.roomplannerar.flutter',
          appStoreId: _id,
        ),
        isEmpty,
      );
    },
  );
}

import 'package:flutter_test/flutter_test.dart';
import 'package:room_planner_ar/features/catalog/domain/catalog.dart';
import 'package:room_planner_ar/features/catalog/domain/model_download.dart';
import 'package:room_planner_ar/features/catalog/presentation/category_controller.dart';

import '../../support/catalog_fixtures.dart';
import '../../support/catalog_harness.dart';

typedef Category = ({
  CategoryOpen Function() open,
  CategoryController controller,
  void Function() leave,
});

Future<Category> openCategory(
  CatalogHarness h,
  String category, {
  String? room,
}) async {
  final provider = categoryControllerProvider(h.opening(category, room));
  final subscription = h.container.listen(provider, (_, _) {});
  return (
    open: () => h.container.read(provider) as CategoryOpen,
    controller: h.container.read(provider.notifier),
    leave: subscription.close,
  );
}

Future<CatalogHarness> launched() async {
  final h = CatalogHarness();
  await h.launch();
  return h;
}

CatalogTag tag(CategoryOpen state, String tagId) =>
    [for (final type in state.tagTypes) ...type.tags]
        .firstWhere((t) => t.id == tagId);

List<String> shown(CategoryOpen state) => [for (final m in state.models) m.id];

/// Opens the sheet, turns [tags] on and applies.
void apply(Category c, List<String> tags) {
  c.controller.openFilter();
  for (final t in tags) {
    c.controller.editFilter((d) => d.toggle(tag(c.open(), t)));
  }
  c.controller.applyFilter();
}

void main() {
  test('modelCatalog_categoryModelList_openACategoryFromARoom', () async {
    final c = await openCategory(await launched(), chairs);

    expect(c.open().name, 'Chairs');
    expect(shown(c.open()), [id(101)]);
    expect(c.open().groups.single.tagIds, {tKitchen});
  });

  test('modelCatalog_tagFiltering_applyTwoTags', () async {
    final c = await openCategory(await launched(), sofas);
    c.controller.clearFilter();
    c.controller.openFilter();
    c.controller.editFilter((d) => d.toggle(tag(c.open(), tLeather)));
    c.controller.editFilter((d) => d.toggle(tag(c.open(), tBlack)));

    expect(c.open().draftCount, 2, reason: '"Show (2)"');
    expect(c.open().models, hasLength(5), reason: 'the grid waits');
    c.controller.applyFilter();

    expect(c.open().models, hasLength(2));
    expect(c.open().groups.map((g) => g.type.name), ['Material', 'Color']);
    expect(c.open().draft, isNull);
  });

  test('modelCatalog_tagFiltering_twoTagsOfTheSameType', () async {
    final c = await openCategory(await launched(), sofas);

    apply(c, [tBlack, tWhite]);

    expect(shown(c.open()), [id(201), id(202), id(203)]);
  });

  test('modelCatalog_tagFiltering_noModelMatchesTheFilter', () async {
    final c = await openCategory(await launched(), sofas);

    apply(c, [tWhite, tWood]);

    expect(c.open().models, isEmpty);
    expect(c.open().groups.expand((g) => g.tagIds), {tKitchen, tWood, tWhite});
    c.controller.clearFilter();
    expect(c.open().models, hasLength(5));
    expect(c.open().groups, isEmpty);
  });

  test('modelCatalog_tagFiltering_closeTheFilterWithoutApplying', () async {
    final c = await openCategory(await launched(), sofas);
    c.controller.openFilter();
    c.controller.editFilter((d) => d.toggle(tag(c.open(), tWood)));

    c.controller.closeFilter();

    expect(c.open().groups.expand((g) => g.tagIds), {tKitchen});
    c.controller.openFilter();
    expect(c.open().draft!.current, {tKitchen});
  });

  test('modelCatalog_tagFiltering_roomTagOfAnInactiveRoom', () async {
    final c = await openCategory(await launched(), sofas);
    c.controller.openFilter();
    c.controller.editFilter((d) => d.clearAll().openType(roomType));
    final type = c.open().tagTypes.first;

    c.controller.editFilter((d) => d.toggle(tag(c.open(), tOffice)));
    expect(c.open().draft!.current, isEmpty);
    c.controller.editFilter((d) => d.toggleAll(type));

    expect(tag(c.open(), tOffice).locked, isTrue);
    expect(c.open().draft!.current, {tKitchen, tBedroom});
    expect(c.open().draft!.allSelected(type), isTrue);
    expect(c.open().draft!.selectedCount(type), 2);
    c.controller.editFilter((d) => d.toggleAll(type));
    expect(c.open().draft!.current, isEmpty);
  });

  test('modelCatalog_tagFiltering_typeLevelBackDiscardsAndSaveKeeps', () async {
    final c = await openCategory(await launched(), sofas);
    c.controller.openFilter();
    c.controller.editFilter((d) => d.openType(color));
    c.controller.editFilter((d) => d.toggle(tag(c.open(), tGrey)));
    c.controller.editFilter((d) => d.discardType());
    expect(c.open().draft!.current, {tKitchen});

    c.controller.editFilter((d) => d.openType(color));
    c.controller.editFilter((d) => d.toggle(tag(c.open(), tGrey)));
    c.controller.editFilter((d) => d.saveType());

    expect(c.open().draft!.selected, {tKitchen, tGrey});
    expect(c.open().draft!.openTypeId, isNull);
    expect(c.open().draftCount, 2);
  });

  test(
    'modelCatalog_appliedTagsAreShownAboveTheModelGrid_removeATagGroup',
    () async {
      final c = await openCategory(await launched(), sofas);
      apply(c, [tBlack, tWhite]);

      c.controller.removeGroup(c.open().groups.last);

      expect(c.open().groups.expand((g) => g.tagIds), {tKitchen});
      expect(c.open().models, hasLength(5));
    },
  );

  test('modelCatalog_appliedTagsAreShownAboveTheModelGrid_filterResetsWhenTheCategoryIsReopened', () async {
    final h = await launched();
    final first = await openCategory(h, sofas);
    apply(first, [tLeather]);
    expect(first.open().models, hasLength(2));

    first.leave();
    await settle();
    final second = await openCategory(h, sofas);

    expect(second.open().groups.expand((g) => g.tagIds), {tKitchen});
  });

  test('modelCatalog_appliedTagsAreShownAboveTheModelGrid_reopenDuringTheExitTransition', () async {
    final h = await launched();
    final first = await openCategory(h, sofas);
    apply(first, [tLeather]);
    first.controller.leave();

    // The old screen is still on its way out, its provider alive.
    final second = await openCategory(h, sofas);

    expect(second.open().groups.expand((g) => g.tagIds), {tKitchen});
    expect(second.open().models, hasLength(5));
    final model = second.open().models.first;
    expect(await first.controller.select(model), SelectOutcome.superseded);
    expect(
      await second.controller.select(model),
      isNot(SelectOutcome.superseded),
    );
  });
}

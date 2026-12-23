/* global jQuery3 */
jQuery3(function ($) {
  $('table.llj-datatable').each(function () {
    var small = $(this).find('tbody tr').length <= 10;
    $(this).DataTable({
      order: [[0, 'asc']],
      pageLength: 10,
      paging: !small,
      searching: !small,
      lengthChange: !small,
      info: !small
    });
  });
});

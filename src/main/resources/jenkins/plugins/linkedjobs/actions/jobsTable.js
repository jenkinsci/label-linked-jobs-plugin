/* global jQuery3 */
jQuery3(function ($) {
  $('table.llj-datatable').each(function () {
    $(this).DataTable({
      order: [[0, 'asc']],
      pageLength: 10
    });
  });
});
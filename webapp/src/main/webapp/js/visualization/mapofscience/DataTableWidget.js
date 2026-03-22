/* $This file is distributed under the terms of the license in LICENSE$ */

$.extend(this, i18nStrings);

var DataTableWidget = Class.extend({

	dom: {
		firstFilterLabel: "554 " + i18nStrings.subdisciplinesString,
		secondFilterLabel: "13 " + i18nStrings.disciplinesString,

		searchBarParentContainerClass: "searchbar",
		paginationContainerClass: "paginatedtabs",
		containerID: "main-science-areas-table-container",
		footerID: "main-science-areas-table-footer",
		firstFilterID: "first-filter",
		secondFilterID: "second-filter",
		filterOptionClass: "filter-option",
		activeFilterClass: "active-filter",
		filterInfoIconClass: "filterInfoIcon",

		percentMappedInfoID: "percent-mapped-info"
	},
	init: function(sciMapWidget) {
		var me = this;
		me.sciMapWidget = sciMapWidget;
		me.widgetType = "MAIN_SCIENCE_AREAS";
		me.currentSelectedFilter = SCIMAP_TYPE.SUBDISCIPLINE;
		me.subdisciplineInfo = {};
		me.disciplineInfo = {};
		me.widget = '';
		me.percentMappedDiv = $("#" + me.dom.percentMappedInfoID);
		me.tableDiv = $('<div />');
		$("#" + me.dom.containerID).append(this.tableDiv);

		$.each(DISCIPLINES, function(index, item) {
			var emptyScienceAreaElement = {
				publicationCount: 0,
				label: item.label
			};
			me.disciplineInfo[index] = emptyScienceAreaElement;
		});

		$.each(SUBDISCIPLINES, function(index, item) {
			var emptyScienceAreaElement = {
				publicationCount: 0,
				label: item.label
			};
			me.subdisciplineInfo[index] = emptyScienceAreaElement;
		});
	},
	loadJsonData: function(data) {

		var me = this;
		me.uri = data.uri;
		me.label = data.label;
		me.pubsWithNoJournals = data.pubsWithNoJournals;
		me.pubsWithInvalidJournals = data.pubsWithInvalidJournals;
		me.pubsMapped = data.pubsMapped;
		me.type = data.type;

		$.each(data.subdisciplineActivity, function(subdiscipline, density) {

			me.subdisciplineInfo[subdiscipline].publicationCount = density;

			var currentSubdisciplinesDiscipline = SUBDISCIPLINES[subdiscipline].discipline;

			if (me.disciplineInfo[currentSubdisciplinesDiscipline]) {

				me.disciplineInfo[currentSubdisciplinesDiscipline].publicationCount =
					me.disciplineInfo[currentSubdisciplinesDiscipline].publicationCount + density;
			}
		});

		$(".hide-dom-on-init").show();
		me.setupView();
	},
	hasKey: function(key) {
		return (this.keyToMarkerManagers.hasOwnProperty(key));
	},
	show: function(key) {
		this.tableDiv.show();
		this.percentMappedDiv.show();
	},
	hide: function(key) {
		this.tableDiv.hide();
		this.percentMappedDiv.hide();
	},
	cleanView: function() {
		this.hide();
	},
	initView: function() {
		this.show();
		this.changeFilter(this.currentSelectedFilter);
	},
	parseIDIntoScienceTypeAreaID: function(rawID) {

		var type = rawID.substring(0, rawID.indexOf("-"));
		var area = rawID.substring(rawID.indexOf("-") + 1);

		return [type, area];
	},
	setupView: function() {

		var me = this;

		var dom = me.dom;
		var filter = $('<div class="science-areas-filter" role="tablist" aria-orientation="horizontal">' +
				'<span id="' + dom.firstFilterID + '" role="tab" aria-selected="true" aria-controls="datatable" class="' + dom.filterOptionClass + ' ' + dom.activeFilterClass + '" tabindex="0">' + dom.firstFilterLabel + '</span> | ' +
				'<span id="' + dom.secondFilterID + '" role="tab" aria-selected="false" aria-controls="datatable" class="' + dom.filterOptionClass + '" tabindex="0">' + dom.secondFilterLabel + '</span>' +
				'<button class="nostyle" id="imageIconTwo" aria-label="information icon">' +
					'<img class="'+ dom.filterInfoIconClass +'" src="'+ infoIconUrl +'" alt="information icon" title="" aria-hidden="true" />' +
				'</button></div>');
		me.tableDiv.append(filter);

		$("#" + dom.firstFilterID + ", #" + dom.secondFilterID).on("keydown", function(e) {
			if (e.key === "Enter" || e.keyCode === 13) {
				$(this).trigger("click");
			}
		});

		const tooltipDataImageIconTwo = {
			title: "<div>" + $('#toolTipTwo').html() + "</div>",
			customClass: "vitroTooltip vitroTooltip-yellow",
			placements: ['right', 'top', 'bottom', 'left'],	
        }

		setTooltip("#imageIconTwo", tooltipDataImageIconTwo)


		initFilter(dom);

		var table = $('<table>');
		table.attr('id', 'datatable');
		table.addClass('datatable-table');

		var thead = $('<thead>');
		var tr = $('<tr>');

		var levelOfScienceAreaTH = $('<th>');
		levelOfScienceAreaTH.html(i18nStrings.scienceAreaLevel);

		var scienceAreasTH = $('<th>');
		scienceAreasTH.attr("id", "science-areas-th");
		if (this.currentSelectedFilter === SCIMAP_TYPE.SUBDISCIPLINE ) {
			scienceAreasTH.html(i18nStrings.subdisciplinesString);
		} else {
			scienceAreasTH.html(i18nStrings.disciplinesString);
		}

		var activityCountTH = $('<th>');
		activityCountTH.html('# ' + i18nStrings.numberOfPubs);
		activityCountTH.attr("id", "activity-count-column");

		var percentageActivityTH = $('<th>');
		percentageActivityTH.html('% ' + i18nStrings.ofActivityString);
		percentageActivityTH.attr("id", "percentage-activity-column");

		tr.append(levelOfScienceAreaTH);
		tr.append(scienceAreasTH);
		tr.append(activityCountTH);
		tr.append(percentageActivityTH);

		thead.append(tr);

		table.append(thead);

		var tbody = $('<tbody>');

		var rowsToInsert = [];
		var i = 0;

		$.each(me.disciplineInfo, function(index, item) {
			rowsToInsert[i++] = '<tr id="' + SCIMAP_TYPE.DISCIPLINE + '-' + index + '" style="color:' + DISCIPLINES[index].color + ';"><td>' + SCIMAP_TYPE.DISCIPLINE + '</td>';
			rowsToInsert[i++] = '<td>' + item.label + '</td>';
			rowsToInsert[i++] = '<td>' + item.publicationCount.toFixed(1) + '</td>';
			rowsToInsert[i++] = '<td>' + (100 * (item.publicationCount / me.pubsMapped)).toFixed(1) + '</td></tr>';
		});


		$.each(me.subdisciplineInfo, function(index, item) {
			rowsToInsert[i++] = '<tr id="' + SCIMAP_TYPE.SUBDISCIPLINE + '-' + index + '" style="color:' + DISCIPLINES[SUBDISCIPLINES[index].discipline].color + ';"><td>' + SCIMAP_TYPE.SUBDISCIPLINE + '</td>';
			rowsToInsert[i++] = '<td>' + item.label + '</td>';
			rowsToInsert[i++] = '<td>' + item.publicationCount.toFixed(1) + '</td>';
			rowsToInsert[i++] = '<td>' + (100 * (item.publicationCount / me.pubsMapped)).toFixed(1) + '</td></tr>';
		});

		tbody.append(rowsToInsert.join(''));

		table.append(tbody);
		// Add aria-labelledby to the table for accessibility
		table.attr('aria-labelledby', dom.firstFilterID + ' ' + dom.secondFilterID);
		me.tableDiv.append(table);

		table.children("tbody").children("tr").on("mouseenter", function() {

			var params = me.parseIDIntoScienceTypeAreaID($(this).attr("id"));
			me.sciMapWidget.mouseIn(params[0], params[1]);
		});

		table.children("tbody").children("tr").on("mouseleave", function() {

			var params = me.parseIDIntoScienceTypeAreaID($(this).attr("id"));
			me.sciMapWidget.mouseOut(params[0], params[1]);
		});

		/*
		 * GMAIL_STYLE_PAGINATION_CONTAINER_CLASS, ACTIVE_DISCIPLINE_SUBDISCIPLINE_FILTER has to be declared
		 * for the filter & pagination to work properly.
		 * */
		GMAIL_STYLE_PAGINATION_CONTAINER_CLASS = me.dom.paginationContainerClass;
		ACTIVE_DISCIPLINE_SUBDISCIPLINE_FILTER = me.currentSelectedFilter;

		if($.inArray(disciplineOrSubdisciplineDataTableFilter, $.fn.dataTableExt.afnFiltering) < 0) {
			$.fn.dataTableExt.afnFiltering.push(disciplineOrSubdisciplineDataTableFilter);
		}

		me.widget = table.dataTable('#datatable', {
		    "dom": '<"' + me.dom.searchBarParentContainerClass
		    			+ '"f><"filterInfo"i><"'
		    			+ me.dom.paginationContainerClass + '"p><"table-separator"><"datatablewrapper"t>',
		    "order": [
		        [2, "desc"], [1,'asc']
		    ],
		    "stripeClasses": [],
		    "columns": [{ "bVisible": false, "bSearchable": false },
		                  null,
		                  null,
		                  null],
		    "pageLength": 13,
		    "info": true,
		    "language": {
				"info": "_START_ - _END_ of _TOTAL_",
				"infoEmpty": i18nStrings.noMatchingScienceAreas,
				"infoFiltered": ""
			},
		    "paginationType": "gmail_style",
		    "drawCallback": function () {

		        /* We check whether max number of allowed comparisions (currently 10) is reached
		         * here as well becasue the only function that is guaranteed to be called during
		         * page navigation is this. No need to bind it to the nav-buttons becuase 1. It is over-ridden
		         * by built-in navigation events & this is much cleaner.
		         * */
//		        checkIfColorLimitIsReached();
		    }
		});

		$('#datatable_paginate').attr('role', 'list')
		const $paginationList = $('<div role="list" class="pagination-wrapper"></div>');

		['#datatable_first', '#datatable_previous', '#datatable_next', '#datatable_last'].forEach(selector => {
			const $button = $(selector)
				.attr('tabindex', 0)
				.attr('role', 'button')
				.wrap('<div role="listitem" class="pagination-item" style="display:inline"></div>');

			// Attach keyboard support
			$button.on('keydown', function(e) {
				if (e.key === "Enter" || e.key === " ") {
					e.preventDefault();
					$(this).trigger("click");
				}
			});

			// Move each listitem into the list container
			$paginationList.append($button.closest('[role="listitem"]'));
		});

		// Replace the old container with the new accessible structure
		$('#datatable_paginate').empty().append($paginationList);

		table.find('tbody > tr').each(function() {
			var $firstTd = $(this).children('td').first();
			var th = $('<th class="ignore-th"></th>').html($firstTd.html());
			$firstTd.replaceWith(th);
		});

		var searchInputBox = $("." + me.dom.searchBarParentContainerClass).find("input[type=search]");
		searchInputBox.css("width", "140px");
		searchInputBox.after(
			"<button class='nostyle' id='searchInfoIcon' aria-label='"+ i18nStrings.infoIconString +"'>" +
				"<img class='filterInfoIcon' src='" + infoIconUrl
				+ "' alt='" + i18nStrings.infoIconString + "' title='' aria-hidden='true' />" +
			"</button>"
		);
		$( document ).on('click', "#reset-search", function() {
			me.widget.fnFilter("");
		});

		const tooltipDataSearchInfoIcon = {
			title: "<div>" + $('#searchInfoTooltipText').html() + "</div>",
			customClass: "vitroTooltip vitroTooltip-yellow",
			placements: ['right', 'top', 'bottom', 'left'],	
        }

		setTooltip("#searchInfoIcon", tooltipDataSearchInfoIcon)


		var csvButton = '<hr class="subtle-hr"/><div id="main-science-areas-table-footer"><a id="csv" href="' +
						entityMapOfScienceSubDisciplineCSVURL +
						'" class="map-of-science-links">' + i18nStrings.saveAllAsCSV + '</a></div>';
		this.tableDiv.append(csvButton);

		var totalPublications = me.pubsWithNoJournals + me.pubsWithInvalidJournals + me.pubsMapped;
		$("#mapped-publications").text(addCommasToNumber(me.pubsMapped));
		$("#percent-mapped").text((100 * me.pubsMapped / totalPublications).toFixed(2));
		$("#total-publications").text(addCommasToNumber(totalPublications));

	},
	changeFilter: function(filterType) {
		var me = this;
		if (filterType === SCIMAP_TYPE.SUBDISCIPLINE) {

			$("#science-areas-th").html(i18nStrings.subdisciplinesString);
			if (me.widget) {
				me.widget.fnSettings()._iDisplayLength = 10;
			}
			me.currentSelectedFilter = SCIMAP_TYPE.SUBDISCIPLINE;
			$("a#csv").attr("href", entityMapOfScienceSubDisciplineCSVURL);

		} else {

			$("#science-areas-th").html(i18nStrings.disciplinesString);
			me.currentSelectedFilter = SCIMAP_TYPE.DISCIPLINE;
			if (me.widget) {
				me.widget.fnSettings()._iDisplayLength = 13;
			}
			$("a#csv").attr("href", entityMapOfScienceDisciplineCSVURL);

		}

		ACTIVE_DISCIPLINE_SUBDISCIPLINE_FILTER = me.currentSelectedFilter;

		if (me.widget) {
			me.widget.fnDraw();
		}
	}
});

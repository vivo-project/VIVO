<#-- $This file is distributed under the terms of the license in LICENSE$ -->

<table id='${tableID}'>
    <caption>
    ${tableCaption} <a href="${fileDownloadLink}"><span class="sr-only">${tableCaption} </span>(.CSV ${i18n().file_capitalized})</a>
    </caption>
    <thead>
    <tr>
        <th>
        ${tableCollaboratorColumnName}
        </th>
        <th>
        ${tableActivityColumnName}
        </th>
    </tr>
    </thead>
    <tbody>

    <#assign addLine = true />
    <#list tableContent.collaborators as collaborator>
        <#if collaborator_index gt 0>
            <#if addLine && collaborator.isVCard>
                <#assign addLine = false />
                <tr>
                    <td colspan="2">
                        <hr />
                    </td>
                </tr>
            </#if>
            <tr>
                <td>
                ${collaborator.collaboratorName}
                </td>
                <td>
                ${tableContent.collaborationMatrix[0][collaborator_index]}
                </td>
            </tr>
        </#if>
    </#list>

    </tbody>
</table>

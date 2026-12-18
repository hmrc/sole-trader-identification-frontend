/*
 * Copyright 2025 HM Revenue & Customs
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package uk.gov.hmrc.soletraderidentificationfrontend.services

import play.api.i18n.Messages
import play.api.mvc.Call
import uk.gov.hmrc.govukfrontend.views.Aliases
import uk.gov.hmrc.govukfrontend.views.Aliases.{Actions, Key, SummaryListRow, Value}
import uk.gov.hmrc.govukfrontend.views.viewmodels.content.{HtmlContent, Text}
import uk.gov.hmrc.govukfrontend.views.viewmodels.summarylist.ActionItem
import uk.gov.hmrc.http.InternalServerException
import uk.gov.hmrc.soletraderidentificationfrontend.config.AppConfig
import uk.gov.hmrc.soletraderidentificationfrontend.controllers.routes
import uk.gov.hmrc.soletraderidentificationfrontend.models.{Address, ConfirmOverseasTaxIdentifier, IndividualDetails}
import uk.gov.hmrc.soletraderidentificationfrontend.models.enumerations.YesNo
import uk.gov.hmrc.soletraderidentificationfrontend.utils.DateHelper.formatDate

import javax.inject.{Inject, Singleton}

@Singleton
class CheckYourAnswersRowBuilder @Inject() () {

  def buildUKDetailsSummaryListRows(journeyId: String,
                                    individualDetails: IndividualDetails,
                                    optAddress: Option[Address],
                                    optSaPostcode: Option[String],
                                    enableSautrCheck: Boolean
                                   )(implicit messages: Messages, config: AppConfig): Seq[SummaryListRow] = {

    val firstNameRow = buildSummaryRow(
      messages("check-your-answers.first_name"),
      individualDetails.firstName,
      routes.CaptureFullNameController.show(journeyId)
    )

    val lastNameRow = buildSummaryRow(
      messages("check-your-answers.last_name"),
      individualDetails.lastName,
      routes.CaptureFullNameController.show(journeyId)
    )

    val dateOfBirthRow = buildSummaryRow(
      messages("check-your-answers.dob"),
      formatDate(individualDetails.dateOfBirth),
      routes.CaptureDateOfBirthController.show(journeyId)
    )

    val ninoRow = buildSummaryRow(
      messages("check-your-answers.nino"),
      individualDetails.optNino match {
        case Some(nino) => nino.grouped(2).mkString(" ")
        case None       => messages("check-your-answers.no_nino")
      },
      routes.CaptureNinoController.show(journeyId)
    )

    val sautrRow = if (enableSautrCheck) {
      Some(
        buildSummaryRow(
          messages("check-your-answers.sautr"),
          individualDetails.optSautr match {
            case Some(utr) => utr
            case None      => messages("check-your-answers.no_sautr")
          },
          routes.CaptureSautrController.show(journeyId)
        )
      )
    } else {
      None
    }

    val saPostcodeRow = if (individualDetails.optSautr.isDefined && individualDetails.optNino.isEmpty) {
      Some(
        buildSummaryRow(
          messages("check-your-answers.sa_postcode"),
          optSaPostcode match {
            case Some(saPostcode) => saPostcode
            case None             => messages("check-your-answers.no_sa_postcode")
          },
          routes.CaptureSaPostcodeController.show(journeyId)
        )
      )
    } else {
      None
    }

    val addressRow = optAddress.map { address =>
      val formattedAddress = Seq(
        Some(address.line1),
        Some(address.line2),
        address.line3,
        address.line4,
        address.line5,
        address.postcode,
        Some(config.getCountryName(address.countryCode, messages.lang.code))
      ).flatten.mkString("<br>")

      buildSummaryRow(
        messages("check-your-answers.home_address"),
        formattedAddress,
        routes.CaptureAddressController.show(journeyId)
      )
    }

    Seq(firstNameRow, lastNameRow, dateOfBirthRow, ninoRow) ++ addressRow ++ sautrRow ++ saPostcodeRow

  }

  def buildOverseasDetailsSummaryListRows(journeyId: String,
                                          individualDetails: IndividualDetails,
                                          enableSautrCheck: Boolean,
                                          optConfirmOverseasTaxId: Option[ConfirmOverseasTaxIdentifier],
                                          optOverseasTaxIdCountry: Option[String]
                                         )(implicit messages: Messages, config: AppConfig): Seq[Aliases.SummaryListRow] =
    if (individualDetails.optNino.isEmpty && enableSautrCheck) {

      optConfirmOverseasTaxId match {
        case Some(confirmOverseasTaxId) =>
          confirmOverseasTaxId.hasOverseasTaxIdentifier match {
            case YesNo.Yes =>
              optOverseasTaxIdCountry match {
                case Some(overseasTaxIdCountry) =>
                  Seq(
                    createOverseasTaxIdProvidedRow(journeyId, confirmOverseasTaxId.overseasTaxIdentifier.get),
                    createOverseasTaxIdCountryRow(journeyId, overseasTaxIdCountry)
                  )
                case None => throw new InternalServerException("Error: Overseas tax identifier confirmation found, but country not found")
              }
            case YesNo.No => Seq(createOverseasTaxIdNotProvidedRow(journeyId))
          }
        // In-flight journeys from before the confirmation was stored: nothing saved means the user answered "No"
        case None => Seq(createOverseasTaxIdNotProvidedRow(journeyId))
      }
    } else Seq()

  private def buildSummaryRow(key: String, value: String, changeLink: Call)(implicit messages: Messages) = SummaryListRow(
    key   = Key(content = Text(key)),
    value = Value(HtmlContent(value)),
    actions = Some(
      Actions(items =
        Seq(
          ActionItem(
            href               = changeLink.url,
            content            = Text(messages("base.change")),
            visuallyHiddenText = Some(key)
          )
        )
      )
    )
  )

  private def createOverseasTaxIdCountryRow(journeyId: String, country: String)(implicit
    messages: Messages,
    appConfig: AppConfig
  ): Aliases.SummaryListRow =
    buildSummaryRow(
      key        = messages("check-your-answers.tax_identifier_country"),
      value      = appConfig.getCountryName(country, messages.lang.code),
      changeLink = routes.CaptureOverseasTaxIdentifierCountryController.show(journeyId)
    )

  private def createOverseasTaxIdProvidedRow(journeyId: String, overseasTaxIdentifier: String)(implicit messages: Messages): Aliases.SummaryListRow =
    buildSummaryRow(
      key        = messages("check-your-answers.tax_identifier"),
      value      = messages("check-your-answers.tax_identifier_yes", overseasTaxIdentifier),
      changeLink = routes.CaptureOverseasTaxIdentifierController.show(journeyId)
    )

  private def createOverseasTaxIdNotProvidedRow(journeyId: String)(implicit messages: Messages): Aliases.SummaryListRow =
    buildSummaryRow(
      key        = messages("check-your-answers.tax_identifier"),
      value      = messages("app.common.no"),
      changeLink = routes.CaptureOverseasTaxIdentifierController.show(journeyId)
    )
}

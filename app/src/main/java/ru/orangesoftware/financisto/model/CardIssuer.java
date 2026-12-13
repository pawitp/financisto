/*******************************************************************************
 * Copyright (c) 2010 Denis Solonenko.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the GNU Public License v2.0
 * which accompanies this distribution, and is available at
 * http://www.gnu.org/licenses/old-licenses/gpl-2.0.html
 * 
 * Contributors:
 *     Denis Solonenko - initial API and implementation
 ******************************************************************************/
package ru.orangesoftware.financisto.model;

import ru.orangesoftware.financisto.R;
import ru.orangesoftware.financisto.utils.EntityEnum;

public enum CardIssuer implements EntityEnum {

	DEFAULT(R.string.card_issuer_default),
	VISA(R.string.card_issuer_visa),
	VISA_ELECTRON(R.string.card_issuer_electron),
	MASTERCARD(R.string.card_issuer_mastercard),
	MAESTRO(R.string.card_issuer_maestro),
	CIRRUS(R.string.card_issuer_cirrus),
	AMEX(R.string.card_issuer_amex),
	JCB(R.string.card_issuer_jcb),
	DINERS(R.string.card_issuer_diners),
	DISCOVER(R.string.card_issuer_discover),
	MIR(R.string.card_issuer_mir),
	NETS(R.string.card_issuer_nets),
	UNIONPAY(R.string.card_issuer_unionpay);

	public final int titleId;

	CardIssuer(int titleId) {
		this.titleId = titleId;
	}

	@Override
	public int getTitleId() {
		return titleId;
	}

	@Override
	public int getIconId() {
		return R.drawable.symbol_credit_card;
	}

}